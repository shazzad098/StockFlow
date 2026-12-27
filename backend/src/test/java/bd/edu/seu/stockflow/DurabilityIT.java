package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.sales.application.SalesService;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.*;

class DurabilityIT extends ShopFixture {
    @Autowired SalesService sales;
    @Autowired Flyway flyway;

    private Map<String,Object> evidence(long id) {
        return db.queryForMap("""
            select i.number,i.snapshot_json::text snapshot,s.total,
                (select sum(a.amount) from payment_allocations a where a.sale_id=s.id) paid,
                (select string_agg(concat(m.id,'/',m.delta,'/',m.balance_after),',' order by m.id)
                   from stock_movements m join sale_items l on l.id=m.source_line_id
                   where m.source_type='SALE_ITEM' and l.sale_id=s.id) movements
            from sales s join invoices i on i.sale_id=s.id where s.id=?
            """,id);
    }

    @Test
    void committedRowsSurvivePostgresRestart() throws Exception {
        var actor=user(Role.CASHIER);
        var item=sku();
        open(item,10,actor.id());
        var key=UUID.randomUUID();
        var cart=new Cart(null,null,List.of(new Item(item.variantId(),2,null)),null,null,"CASH","460.00",null,null,null);
        var posted=sales.checkout(actor,key,cart).body();
        var before=evidence(posted.id());
        assertThat(before.get("movements").toString()).endsWith("/-2/8");
        assertThat(before.get("paid").toString()).isEqualTo("460.00");
        var start=db.queryForObject("select pg_postmaster_start_time()::text",String.class);
        var pool=db.getDataSource().unwrap(com.zaxxer.hikari.HikariDataSource.class);
        pool.getHikariPoolMXBean().softEvictConnections();
        restartIsolatedCluster();
        pool.getHikariPoolMXBean().softEvictConnections();
        var after=db.queryForObject("select pg_postmaster_start_time()::text",String.class);
        assertThat(after).isNotEqualTo(start);
        flyway.validate();
        assertThat(evidence(posted.id())).isEqualTo(before);
        assertThat(stock(item)).isEqualTo(8);
        var replay=sales.checkout(actor,key,cart);
        assertThat(replay.replay()).isTrue();
        assertThat(replay.body()).isEqualTo(posted);
        reconcile();
        System.out.printf("Restart verified: %s -> %s; invoice=%s paid=460.00 movement=-2 stock=8 replay=true%n",
                start,after,posted.invoiceNumber());
    }
}
