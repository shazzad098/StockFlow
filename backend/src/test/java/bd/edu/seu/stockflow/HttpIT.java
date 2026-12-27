package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.platform.web.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.autoconfigure.exclude=" +
        "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration," +
        "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration")
@AutoConfigureMockMvc
@Import(HttpIT.Probe.class)
class HttpIT {
    @RestController
    static class Probe {
        record Input(@Positive int quantity) {}
        @PostMapping("/api/v1/probe")
        PageResponse<Integer> echo(@Valid @RequestBody Input input,
                @RequestParam(defaultValue="20") int size) {
            return new PageResponse.Window(0,size).of(java.util.List.of(input.quantity()),1);
        }
    }
    @Autowired MockMvc mvc;

    @Test
    void rejectsBadJsonAndReportsFields() throws Exception {
        for (String json : java.util.List.of("{","{\"quantity\":1,\"roles\":[]}","{\"quantity\":1.2}"))
            mvc.perform(post("/api/v1/probe").header("X-Request-Id","fixture-01")
                    .with(user("test")).with(csrf()).contentType("application/json").content(json))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MALFORMED_JSON"))
                    .andExpect(header().string("X-Request-Id","fixture-01"))
                    .andExpect(jsonPath("$.requestId").value("fixture-01"));
        mvc.perform(post("/api/v1/probe").with(user("test")).with(csrf())
                .contentType("application/json").content("{\"quantity\":0}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.details.quantity").exists());
    }

    @Test
    void enforcesPageLimits() throws Exception {
        mvc.perform(post("/api/v1/probe?size=101").with(user("test")).with(csrf())
                .contentType("application/json").content("{\"quantity\":1}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_FILTER"));
        mvc.perform(post("/api/v1/probe").with(user("test")).with(csrf())
                .contentType("application/json").content("{\"quantity\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void csrfAndApiSchema() throws Exception {
        mvc.perform(get("/api/v1/csrf")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control","no-store"))
                .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN")).andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(post("/api/v1/probe")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        mvc.perform(get("/api/v1/openapi")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/csrf'].get").exists())
                .andExpect(jsonPath("$.components.schemas.Token.properties.token.type").value("string"));
    }
}
