package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.application.StaffService;
import bd.edu.seu.stockflow.identity.domain.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc(printOnlyOnFailure=false,print=org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
class SessionIT extends PostgresITSupport {
    private static final String API="/api/v1/";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired StaffService staff;
    final String secret=UUID.randomUUID().toString();

    ResultActions send(MockHttpSession session,MockHttpServletRequestBuilder call,Object data) throws Exception {
        var result=mvc.perform(get(API+"csrf").session(session)).andExpect(status().isOk()).andReturn();
        String token=mapper.readTree(result.getResponse().getContentAsByteArray()).get("token").asText();
        return mvc.perform(call.session(session).header("X-CSRF-TOKEN",token)
                .contentType("application/json").content(mapper.writeValueAsBytes(data)));
    }

    MockHttpSession signIn(String login) throws Exception {
        var before=new MockHttpSession();
        var after=(MockHttpSession) send(before,post(API+"sessions"),Map.of("login",login,"password",secret))
                .andExpect(status().isOk()).andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn().getRequest().getSession(false);
        assertThat(before.isInvalid()).isTrue();
        assertThat(after.getId()).isNotEqualTo(before.getId());
        return after;
    }

    @Test
    void suspendingOrChangingRolesRevokesNextRequest() throws Exception {
        staff.create(null,new StaffService.NewUser("admin07","Admin",Set.of(Role.ADMIN),secret));
        var admin=signIn(" ADMIN07 ");
        var body=Map.of("login","Cash07","name","Cashier","roles",List.of("CASHIER"),"initialPassword",secret);
        var created=send(admin,post(API+"users"),body).andExpect(status().isCreated()).andReturn();
        long id=mapper.readTree(created.getResponse().getContentAsByteArray()).get("id").asLong();
        send(admin,post(API+"users"),body).andExpect(status().isConflict());
        var cashier=signIn("cash07");
        mvc.perform(get(API+"sessions/current").session(cashier)).andExpect(status().isOk());
        for (String url:List.of("users","reports/profit","login-events"))
            mvc.perform(get(API+url).session(cashier)).andExpect(status().isForbidden());
        mvc.perform(get(API+"users?role=CASHIER&q=cash07").session(admin))
                .andExpect(jsonPath("$.totalElements").value(1));
        var access=Map.of("version",0,"enabled",false,"roles",List.of("CASHIER"));
        send(admin,patch(API+"users/"+id),access).andExpect(status().isOk());
        mvc.perform(get(API+"sessions/current").session(cashier)).andExpect(status().isUnauthorized());
        send(admin,patch(API+"users/"+id),access).andExpect(status().isConflict())
                .andExpect(jsonPath("$.details.currentVersion").value(1));
        send(new MockHttpSession(),post(API+"sessions"),Map.of("login","cash07","password",secret))
                .andExpect(status().isUnauthorized());
        send(admin,patch(API+"users/"+id),Map.of("version",1,"enabled",true,"roles",List.of("CASHIER")))
                .andExpect(status().isOk());
        var again=signIn("cash07");
        send(admin,patch(API+"users/"+id),Map.of("version",2,"enabled",true,"roles",List.of("DRIVER")))
                .andExpect(status().isOk());
        mvc.perform(get(API+"sessions/current").session(again)).andExpect(status().isUnauthorized());
        mvc.perform(get(API+"login-events?userId="+id).session(admin))
                .andExpect(jsonPath("$.items[0].outcome").value("REVOKED"));
        send(admin,delete(API+"sessions/current"),null).andExpect(status().isNoContent());
        assertThat(admin.isInvalid()).isTrue();
    }

    @Test
    void profilePasswordAndCsrf() throws Exception {
        staff.create(null,new StaffService.NewUser("profile07","Name",Set.of(Role.MANAGER),secret));
        var first=signIn("profile07");
        var other=signIn("profile07");
        mvc.perform(patch(API+"profile").session(first)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        send(first,patch(API+"profile"),Map.of("name","দোকান","version",0))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("দোকান"));
        send(first,post(API+"profile/password"),
                Map.of("currentPassword",secret,"newPassword",UUID.randomUUID().toString()))
                .andExpect(status().isNoContent());
        mvc.perform(get(API+"sessions/current").session(other)).andExpect(status().isUnauthorized());
    }
}
