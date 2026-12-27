package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.*;
import bd.edu.seu.stockflow.inventory.domain.StockKey;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.web.Rejection;
import bd.edu.seu.stockflow.sales.application.SalesService;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.*;

class ConcurrencyIT extends ShopFixture {
    @Autowired SalesService sales;
    record Request(Actor actor,int qty,UUID key) {}
    record Outcome(int pid,Intents.Result<SalesService.Posted> posted) {}

    private Callable<Outcome> worker(StockKey sku,CyclicBarrier barrier,Request request) {
        return ()->{
            var pid=new AtomicInteger();
            try {
                var result=tx.execute(status->{
                    db.execute("set local lock_timeout='10s'");
                    pid.set(db.queryForObject("select pg_backend_pid()",Integer.class));
                    try {
                        barrier.await(10,TimeUnit.SECONDS);
                    } catch(Exception e) {throw new IllegalStateException("Race failed to start",e);}
                    var cart=new Cart(null,sku.warehouseId(),List.of(new Item(sku.variantId(),request.qty(),null)),
                            null,null,"CASH",(request.qty()*230)+".00",null,null,null);
                    return sales.checkout(request.actor(),request.key(),cart);
                });
                return new Outcome(pid.get(),result);
            } catch(Rejection error) {
                if(error.error.status()!=409||!error.error.code().equals("INSUFFICIENT_STOCK"))throw error;
                return new Outcome(pid.get(),null);
            }
        };
    }

    private List<Outcome> race(ExecutorService pool,StockKey sku,Request a,Request b) throws Exception {
        var barrier=new CyclicBarrier(2);
        var futures=pool.invokeAll(List.of(worker(sku,barrier,a),worker(sku,barrier,b)),25,TimeUnit.SECONDS);
        var first=futures.getFirst().get();
        var second=futures.getLast().get();
        assertThat(first.pid()).isPositive().isNotEqualTo(second.pid());
        return List.of(first,second);
    }

    private void assertOnePosting(StockKey sku) {
        assertThat(db.queryForObject("""
            select count(*) from sale_items l join invoices i on i.sale_id=l.sale_id
            join payment_allocations a on a.sale_id=l.sale_id
            join outbox_events e on e.aggregate_id=i.id and e.type='INVOICE_PDF' where l.variant_id=?
            """,Integer.class,sku.variantId())).isOne();
        assertThat(db.queryForObject("select count(*) from sale_items where variant_id=?",Integer.class,sku.variantId())).isOne();
        assertThat(db.queryForObject("""
            select count(*) from stock_movements m join inventory i on i.id=m.inventory_id
            where i.variant_id=? and m.delta<0
            """,Integer.class,sku.variantId())).isOne();
        assertThat(db.queryForObject("select sum(qty) from sale_items where variant_id=?",Integer.class,sku.variantId()))
            .isEqualTo(10-stock(sku));
    }

    @Test
    void competingCashiers() throws Exception {
        var a=user(Role.CASHIER);
        var b=user(Role.CASHIER);
        int twos=0;
        try(var pool=Executors.newFixedThreadPool(2)){
            for(int round=1;round<=50;round++){
                var sku=sku();
                open(sku,10,a.id());
                var outcomes=race(pool,sku,new Request(a,8,UUID.randomUUID()),new Request(b,7,UUID.randomUUID()));
                assertThat(outcomes.stream().filter(o->o.posted()!=null).count()).as("round %s",round).isOne();
                assertOnePosting(sku);
                int remaining=stock(sku);
                assertThat(remaining).isIn(2,3);
                if(remaining==2)twos++;
                reconcile();
                System.out.printf("Race %02d sessions %d/%d committed=1 conflicts=1 invoices=1 stock=%d%n",
                        round,outcomes.getFirst().pid(),outcomes.getLast().pid(),remaining);
            }
        }
        assertThat(db.queryForObject("select count(*) from sales where cashier_id in (?,?)",Integer.class,a.id(),b.id()))
            .isEqualTo(50);
        assertThat(db.queryForObject("select count(*) from request_keys where actor_id in (?,?)",Integer.class,a.id(),b.id()))
            .isEqualTo(50);
        System.out.printf("T04 passed 50 races. Remaining 2: %d, remaining 3: %d%n",twos,50-twos);
    }

    @Test
    void duplicateKeys() throws Exception {
        var sku=sku();
        var actor=user(Role.CASHIER);
        open(sku,10,actor.id());
        var command=new Request(actor,8,UUID.randomUUID());
        try(var pool=Executors.newFixedThreadPool(2)){
            var results=race(pool,sku,command,command);
            var first=results.getFirst().posted();
            var second=results.getLast().posted();
            assertThat(first.replay()).isNotEqualTo(second.replay());
            assertThat(first.body()).isEqualTo(second.body());
            assertThat(stock(sku)).isEqualTo(2);
            assertOnePosting(sku);
            reconcile();
        }
    }
}
