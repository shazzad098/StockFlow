package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.*;
import bd.edu.seu.stockflow.inventory.domain.StockKey;
import bd.edu.seu.stockflow.sales.application.*;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import static org.assertj.core.api.Assertions.*;

@Import(CheckoutIT.FailOnce.class)
class CheckoutIT extends ShopFixture {
    @TestConfiguration
    static class FailOnce {
        final AtomicBoolean armed=new AtomicBoolean();
        @EventListener public void inserted(SalesService.InvoiceInserted event) {
            if(armed.getAndSet(false))throw new IllegalStateException("Injected after invoice");
        }
    }
    @Autowired FailOnce fail;
    @Autowired SalesService sales;
    @Autowired Quotes quotes;
    @Autowired javax.sql.DataSource source;

    private Cart cash(StockKey first,StockKey second) {
        return new Cart(null,null,List.of(new Item(first.variantId(),1,null),
                new Item(second.variantId(),1,null)),null,null,"CASH","460.00",null,null,null);
    }

    @Test
    void twoLineRollbackAndRetry() throws Exception {
        var user=user(Role.CASHIER);
        var first=sku();var second=sku();
        open(first,10,user.id());open(second,10,user.id());
        var key=UUID.randomUUID();
        var cart=cash(first,second);
        var tables=List.of("sales","invoices","sale_items","payments","payment_allocations","stock_movements",
                "outbox_events","request_keys","audit_logs");
        var counts=tables.stream().map(t->db.queryForObject("select count(*) from "+t,Long.class)).toList();
        fail.armed.set(true);
        assertThatThrownBy(()->sales.checkout(user,key,cart)).hasMessage("Injected after invoice");
        // Bypass the application pool so no persistence context or transaction can mask a failed rollback.
        var pool=source.unwrap(com.zaxxer.hikari.HikariDataSource.class);
        try(var fresh=java.sql.DriverManager.getConnection(pool.getJdbcUrl(),pool.getUsername(),pool.getPassword());
            var statement=fresh.createStatement()) {
            for(int i=0;i<tables.size();i++){
                try(var rows=statement.executeQuery("select count(*) from "+tables.get(i))){
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getLong(1)).as(tables.get(i)).isEqualTo(counts.get(i));
                }
            }
            try(var rows=statement.executeQuery("select sum(on_hand) from inventory where variant_id in ("+
                    first.variantId()+","+second.variantId()+")")){
                assertThat(rows.next()).isTrue();assertThat(rows.getInt(1)).isEqualTo(20);
            }
        }
        var result=sales.checkout(user,key,cart);
        assertThat(result.replay()).isFalse();
        assertThat(result.body().total()).isEqualTo("460.00");
        assertThat(stock(first)).isEqualTo(9);
        assertThat(stock(second)).isEqualTo(9);
        var replay=sales.checkout(user,key,cash(second,first));
        assertThat(replay.replay()).isTrue();
        assertThat(replay.body()).isEqualTo(result.body());
        assertThat(db.queryForObject("select count(*) from outbox_events where type='INVOICE_PDF' and aggregate_id=?",
                Integer.class,result.body().invoiceId())).isOne();
        assertThat(db.queryForObject("select sum(amount) from payment_allocations where sale_id=?",String.class,
                result.body().id())).isEqualTo("460.00");
        assertThatThrownBy(()->sales.checkout(user,key,cash(first,first))).hasMessage("KEY_REUSED");
        reconcile();
    }

    @Test
    void actorAndPriceBoundPreview() {
        var till=user(Role.CASHIER);
        var other=user(Role.CASHIER);
        var product=sku();
        open(product,10,till.id());
        var input=cash(product,product);
        var preview=quotes.preview(till,input);
        var body=new Cart(null,null,input.items(),null,null,"CASH","460.00",null,preview.previewId(),null);
        assertThatThrownBy(()->sales.checkout(other,UUID.randomUUID(),body)).hasMessage("PRICE_CHANGED");
        db.update("update product_variants set version=version+1 where id=?",product.variantId());
        assertThatThrownBy(()->sales.checkout(till,UUID.randomUUID(),body)).hasMessage("PRICE_CHANGED");
        assertThat(stock(product)).isEqualTo(10);
    }
}
