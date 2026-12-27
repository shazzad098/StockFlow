package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.platform.application.*;
import bd.edu.seu.stockflow.platform.web.Rejection;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import static org.assertj.core.api.Assertions.*;

class IntentsIT extends ShopFixture {
    @Autowired Events events;
    @Autowired Intents intents;
    record Saved(long id) {}

    @Test
    void failedClaimIsReleasedAndReplayChecksRights() {
        long actor=user(Role.MANAGER).id();
        UUID key=UUID.randomUUID();
        var body=Map.of("quantity",1);
        assertThatThrownBy(()->tx.execute(s->intents.execute(actor,"test",key,body,Saved.class,201,Saved::id,
            id->fail("unexpected replay"),()->{
                events.audit(actor,"TEST","TEST",actor);
                events.queue("TEST",actor);
                throw new IllegalStateException("rollback");
            }))).isInstanceOf(IllegalStateException.class);
        assertThat(db.queryForList("select id from request_keys where intent_key=?",key)).isEmpty();
        assertThat(db.queryForList("select id from outbox_events where aggregate_id=? and type='TEST'",actor)).isEmpty();
        assertThat(db.queryForList("select id from audit_logs where actor_id=?",actor)).isEmpty();
        for(int i=0;i<2;i++){
            var result=tx.execute(s->intents.execute(actor,"test",key,body,Saved.class,201,Saved::id,
                    id->assertThat(id).isEqualTo(actor),()->new Saved(actor)));
            assertThat(result.replay()).isEqualTo(i==1);
            assertThat(result.body().id()).isEqualTo(actor);
        }
        assertThatThrownBy(()->tx.execute(s->intents.execute(actor,"test",key,body,Saved.class,201,Saved::id,
                id->{throw Rejection.forbidden();},()->new Saved(actor)))).hasMessage("FORBIDDEN");
        assertThatThrownBy(()->tx.execute(s->intents.execute(actor,"test",key,Map.of("quantity",2),Saved.class,201,
                Saved::id,id->{},()->new Saved(actor)))).hasMessage("KEY_REUSED");
        assertThatThrownBy(()->Intents.key(null)).hasMessage("MISSING_KEY");
    }

    @Test
    void upgradeAndOneInvoice() {
        var config=Flyway.configure().dataSource(db.getDataSource()).schemas("upgrade_sales").defaultSchema("upgrade_sales");
        for(String target:List.of("003","004","005")) {
            var next=config.target(target).load();
            next.migrate();
            next.validate();
        }
        var actor=user(Role.CASHIER);
        tx.executeWithoutResult(status->{
            long sale=db.queryForObject("""
                insert into sales(cashier_id,warehouse_id,subtotal,line_discount,invoice_discount,vat,delivery_fee,total)
                select ?,id,10,0,0,0,0,10 from warehouses where is_default returning id
                """,Long.class,actor.id());
            String sql="insert into invoices(sale_id,number,snapshot_json) values(?,?,'{}')";
            db.update(sql,sale,"T15");
            assertThatThrownBy(()->db.update(sql,sale,"T15b")).isInstanceOf(DataIntegrityViolationException.class);
            status.setRollbackOnly();
        });
    }
}
