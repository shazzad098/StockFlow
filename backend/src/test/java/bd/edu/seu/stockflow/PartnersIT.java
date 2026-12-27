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
import static org.assertj.core.api.Assertions.assertThat;

@AutoConfigureMockMvc
class PartnersIT extends PostgresITSupport {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;

    private RequestPostProcessor actor(Role role) {
        long id=db.queryForObject("insert into users(login_normalized,name,password_hash) values(?,'Demo','disabled') returning id",
                Long.class,UUID.randomUUID().toString());
        var user=new Actor(id,"demo","Demo",null,Set.of(role),0,0);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(user,null,
                List.of(new SimpleGrantedAuthority("ROLE_"+role))));
    }

    @Test
    void customerCreditAndAddressBook() throws Exception {
        var lead=actor(Role.MANAGER);
        var till=actor(Role.CASHIER);
        var response=mvc.perform(post("/api/v1/customers").with(lead).with(csrf()).contentType("application/json")
            .content("""
             {"name":"Demo Twelve","type":"RETAIL","creditLimit":"900.00","addresses":[
                {"label":"Home","address":"Lane A","area":"North","city":"Demo","isDefault":true}]}
            """)).andExpect(status().isCreated()).andExpect(jsonPath("$.creditLimit").value("900.00")).andReturn();
        long id=mapper.readTree(response.getResponse().getContentAsByteArray()).get("id").asLong();
        mvc.perform(post("/api/v1/customers/"+id+"/addresses").with(till).with(csrf()).contentType("application/json")
                .content("{\"label\":\"Shop\",\"address\":\"B\",\"area\":\"South\",\"city\":\"Demo\"}"))
                .andExpect(status().isCreated());
        mvc.perform(patch("/api/v1/customers/"+id).with(till).with(csrf()).contentType("application/json")
                .content("{\"creditLimit\":\"999.00\",\"version\":1}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/customers?q=Twelve").with(till))
                .andExpect(jsonPath("$.items[0].creditLimit").doesNotExist())
                .andExpect(jsonPath("$.items[0].addresses.length()").value(2));
        assertThat(db.queryForObject("select credit_limit from customers where id=?",String.class,id)).isEqualTo("900.00");
        mvc.perform(get("/api/v1/suppliers").with(till)).andExpect(status().isForbidden());
    }

    @Test
    void linksTwoSupplierSkus() throws Exception {
        var manager=actor(Role.MANAGER);
        var product=db.queryForObject("""
            with cat as (insert into categories(name) values('Supplier test') returning id)
            insert into products(name,category_id) select 'Lighting',id from cat returning id
            """,Long.class);
        var ids=db.queryForList("""
            insert into product_variants(product_id,sku,label,unit,purchase_cost,retail_price,wholesale_price)
            values (?,'LINK-A','A','pc',1,2,2),(?,'LINK-B','B','pc',1,2,2) returning id
            """,Long.class,product,product);
        var data=Map.of("company","Demo Supply","contact","Demo","phone","TEST","leadDays",4,"variantIds",ids);
        mvc.perform(post("/api/v1/suppliers").with(manager).with(csrf()).contentType("application/json")
            .content(mapper.writeValueAsBytes(data))).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/suppliers?variantId="+ids.getFirst()).with(manager))
            .andExpect(jsonPath("$.items[0].variantIds.length()").value(2));
    }
}
