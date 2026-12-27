package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.platform.web.Rejection;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import static org.assertj.core.api.Assertions.*;

class LedgerIT extends ShopFixture {
    @Test
    void openingAndRollback() {
        var manager=user(Role.MANAGER);
        var first=sku();
        var second=sku();
        tx.executeWithoutResult(status->{
            var locked=ledger.lock(List.of(second,first,first));
            assertThat(locked).hasSize(2);
            ledger.opening(locked.get(first),5,java.math.BigDecimal.ONE,manager.id());
            status.setRollbackOnly();
        });
        assertThat(stock(first)).isZero();
        open(first,10,manager.id());
        assertThatThrownBy(()->open(first,1,manager.id())).isInstanceOf(Rejection.class);
        assertThat(stock(first)).isEqualTo(10);
        assertThat(stock(second)).isZero();
        assertThatThrownBy(()->db.update("update stock_movements set delta=1 where actor_id=?",manager.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(db.queryForObject("select unit_cost from stock_movements where actor_id=?",String.class,manager.id()))
                .isEqualTo("160.000000");
        reconcile();
    }

    @Test
    void upgradeV002() {
        var config=Flyway.configure().dataSource(db.getDataSource()).schemas("upgrade_stock").defaultSchema("upgrade_stock");
        config.target("002").load().migrate();
        db.update("insert into upgrade_stock.categories(name) values('Existing')");
        var next=config.target("003").load();
        next.migrate();
        next.validate();
        assertThat(db.queryForList("select name from upgrade_stock.categories",String.class)).containsExactly("Existing");
    }
}
