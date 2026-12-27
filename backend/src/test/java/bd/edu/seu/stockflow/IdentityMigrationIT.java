package bd.edu.seu.stockflow;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;

class IdentityMigrationIT extends PostgresITSupport {
    @Autowired JdbcTemplate sql;

    @Test
    void normalizedLoginAndWarehouseConstraints(@Autowired Flyway flyway) {
        flyway.validate();
        assertThat(sql.queryForList("select code from roles",String.class))
                .containsExactlyInAnyOrder("ADMIN","MANAGER","CASHIER","DRIVER");
        assertThat(sql.queryForList("select code from warehouses where is_default",String.class))
                .containsExactly("MAIN");
        assertThatThrownBy(() -> sql.update("""
                insert into warehouses(code,name,address,is_default) values('B','B','B',true)
                """)).isInstanceOf(DataIntegrityViolationException.class);
        String insert = "insert into users(login_normalized,name,password_hash) values(?, 'Fixture','disabled')";
        sql.update(insert,"check-id");
        for (var value : java.util.List.of("check-id"," CHECK-ID ","Check-Id"))
            assertThatThrownBy(() -> sql.update(insert,value)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(sql.queryForObject("select count(*) from users where login_normalized='check-id'",Integer.class))
                .isOne();
    }
}
