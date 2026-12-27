package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

@AutoConfigureMockMvc
class CatalogIT extends PostgresITSupport {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;

    RequestPostProcessor as(Role role) {
        long id=db.queryForObject("insert into users(login_normalized,name,password_hash) values(?,'Staff','disabled') returning id",
                Long.class,UUID.randomUUID().toString());
        var actor=new Actor(id,"demo","Demo",null,Set.of(role),0,0);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(actor,null,
                List.of(new SimpleGrantedAuthority("ROLE_"+role))));
    }

    @Test
    void productsAndVisibility() throws Exception {
        var lead=as(Role.MANAGER);
        var till=as(Role.CASHIER);
        var response=mvc.perform(post("/api/v1/categories").with(lead).with(csrf()).contentType("application/json")
                    .content("{\"name\":\"Lighting\"}")).andExpect(status().isCreated()).andReturn();
        long cat=mapper.readTree(response.getResponse().getContentAsByteArray()).get("id").asLong();
        var variants=new ArrayList<Map<String,Object>>();
        for(int watt:List.of(5,12,18)) variants.add(Map.of("label",watt+" W","sku","osa-%03d".formatted(watt),
            "unit","pc","retailPrice",watt==5?"90.00":watt==12?"150.00":"230.00",
            "wholesalePrice","80.00","purchaseCost","65.00"));
        var body=mapper.writeValueAsString(Map.of("name","Osaka Eco LED Bulb","categoryId",cat,"variants",variants));
        var created=mvc.perform(post("/api/v1/products").with(lead).with(csrf()).contentType("application/json")
            .content(body)).andExpect(status().isCreated()).andExpect(jsonPath("$.variants.length()").value(3))
            .andExpect(jsonPath("$.variants[2].sku").value("OSA-018")).andReturn();
        var product=mapper.readTree(created.getResponse().getContentAsByteArray());
        long id=product.get("id").asLong();
        long sku=product.get("variants").get(2).get("id").asLong();
        mvc.perform(post("/api/v1/products").with(lead).with(csrf()).contentType("application/json").content(body))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_CODE"));
        mvc.perform(get("/api/v1/products?q=osaka").with(till)).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(content().string(not(containsString("purchaseCost"))));
        mvc.perform(get("/api/v1/variants?q=osa-018").with(till)).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(content().string(not(containsString("purchaseCost"))));
        mvc.perform(get("/api/v1/products/"+id).with(as(Role.DRIVER))).andExpect(status().isForbidden());
        String change="{\"version\":0,\"retailPrice\":\"240.00\",\"reason\":\"test\"}";
        mvc.perform(patch("/api/v1/variants/"+sku).with(till).with(csrf()).contentType("application/json").content(change))
            .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/variants/"+sku).with(lead).with(csrf()).contentType("application/json").content(change))
            .andExpect(status().isOk()).andExpect(jsonPath("$.retailPrice").value("240.00"));
        mvc.perform(patch("/api/v1/products/"+id).with(lead).with(csrf()).contentType("application/json")
            .content("{\"version\":0,\"active\":false}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/variants?q=osa-018").with(till)).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/products/"+id).with(till)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/products/"+id).with(lead)).andExpect(jsonPath("$.active").value(false));
    }
}
