package bd.edu.seu.stockflow;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;

class CatalogueMigrationIT extends PostgresITSupport {
    @Autowired JdbcTemplate sql;

    @Test
    void upgradesIdentityWithExistingStaff(@Autowired DataSource db) {
        var config=Flyway.configure().dataSource(db).schemas("upgrade_two").defaultSchema("upgrade_two");
        config.target("001").load().migrate();
        sql.update("insert into upgrade_two.users(login_normalized,name,password_hash) values('seed','Demo','disabled')");
        var upgraded=config.target("002").load();
        upgraded.migrate();
        upgraded.validate();
        assertThat(sql.queryForObject("select name from upgrade_two.users where login_normalized='seed'",String.class))
                .isEqualTo("Demo");
    }

    @Test
    void constraintsAndAutomaticBalance() {
        var category=sql.queryForObject("insert into categories(name) values('Fixture 10') returning id",Long.class);
        var product=sql.queryForObject("insert into products(name,category_id) values('LED',?) returning id",Long.class,category);
        String insert="""
                insert into product_variants(product_id,sku,barcode,label,unit,purchase_cost,retail_price,wholesale_price)
                values(?,?,?,'18 W','pc',160,230,220)
                """;
        var id=sql.queryForObject(insert+" returning id",Long.class,product,"TEST-10","ABC10");
        assertThat(sql.queryForList("select on_hand from inventory where variant_id=?",Integer.class,id)).containsExactly(0);
        for (String[] row:new String[][]{{"TEST-10","DEF10"},{"OTHER","ABC10"},{"test-10",null}})
            assertThatThrownBy(()->sql.update(insert,product,row[0],row[1])).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(()->sql.update("update inventory set on_hand=-1 where variant_id=?",id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(()->sql.update("insert into inventory(variant_id,warehouse_id) select ?,id from warehouses where is_default",id))
                .isInstanceOf(DataIntegrityViolationException.class);
        var buyer=sql.queryForObject("insert into customers(name,type) values('Demo','RETAIL') returning id",Long.class);
        String address="insert into customer_addresses(customer_id,address,area,city,latitude,longitude) values(?,'A','B','C',?,?)";
        sql.update(address,buyer,null,null);
        sql.update(address,buyer,90,-180);
        for (Integer[] pin:new Integer[][]{{90,null},{null,40},{91,0},{0,181}})
            assertThatThrownBy(()->sql.update(address,buyer,pin[0],pin[1])).isInstanceOf(DataIntegrityViolationException.class);
    }
}
