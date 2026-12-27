package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.purchasing.application.*;
import bd.edu.seu.stockflow.platform.web.Rejection;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.*;

class ReceivingIT extends ShopFixture {
    @Autowired Orders orders;
    @Autowired Receiving receiving;
    @Test
    void partialReceipt() {
        long supplier=db.queryForObject("""
            insert into suppliers(company,contact,phone,lead_days) values('Shop','Test','Demo',2) returning id
            """,Long.class);
        var actor=user(Role.MANAGER);
        var sku=sku();
        open(sku,10,actor.id());
        var order=orders.draft(actor,new Orders.Draft(supplier,"Demo-16",
                List.of(new Orders.Line(sku.variantId(),10,"150.00")),"0.00","0.01",null));
        orders.update(actor,order.id(),new Orders.Change(0L,"ORDERED",null));
        long item=order.items().getFirst().id();
        var key=UUID.randomUUID();
        var six=new Receiving.Request(sku.warehouseId(),List.of(new Receiving.Item(item,6)));
        var result=receiving.post(actor,order.id(),key,six);
        assertThat(result.body().remaining()).containsExactly(new Receiving.Remaining(item,4));
        var replay=receiving.post(actor,order.id(),key,six);
        assertThat(replay.replay()).isTrue();
        assertThat(replay.body()).isEqualTo(result.body());
        assertThat(stock(sku)).isEqualTo(16);
        assertThat(orders.get(order.id()).due()).isEqualTo("900.01");
        var five=new Receiving.Request(sku.warehouseId(),List.of(new Receiving.Item(item,5)));
        assertThatThrownBy(()->receiving.post(actor,order.id(),UUID.randomUUID(),five))
                .isInstanceOf(Rejection.class).hasMessage("OVER_RECEIPT");
        var four=new Receiving.Request(sku.warehouseId(),List.of(new Receiving.Item(item,4)));
        assertThat(receiving.post(actor,order.id(),UUID.randomUUID(),four).body().state()).isEqualTo("RECEIVED");
        assertThat(stock(sku)).isEqualTo(20);
        assertThat(db.queryForObject("select avg_cost from inventory where variant_id=?",String.class,sku.variantId()))
                .isEqualTo("155.000500");
        assertThat(orders.get(order.id()).due()).isEqualTo("1500.01");
        assertThat(db.queryForObject("select count(*) from receipts where purchase_id=?",Integer.class,order.id())).isEqualTo(2);
        reconcile();
    }
}
