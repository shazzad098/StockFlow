package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.dispatch.application.*;
import bd.edu.seu.stockflow.dispatch.application.Dispatch.Change;
import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.sales.application.*;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.*;

class DispatchIT extends ShopFixture {
    @Autowired Dispatch dispatch;
    @Autowired Destinations destinations;
    @Autowired Quotes quotes;
    @Autowired SalesService sales;

    @Test
    void noLedgerWritesAndClosedStopsArePrivate(){
        var manager=user(Role.MANAGER);
        var first=user(Role.DRIVER);
        var second=user(Role.DRIVER);
        var key=sku();open(key,10,manager.id());
        long customer=db.queryForObject("insert into customers(name,type) values('Demo','RETAIL') returning id",Long.class);
        long address=db.queryForObject("""
            insert into customer_addresses(customer_id,label,address,area,city)
            values(?,'Home','No pin','North','Demo') returning id
            """,Long.class,customer);
        var fee=destinations.quote(manager,new Destinations.Request(address,"MANUAL","80.00"));
        var items=List.of(new Item(key.variantId(),1,null));
        var cart=new Cart(customer,null,items,null,fee.quoteId(),"CASH","310.00",null,null,null);
        var review=quotes.preview(manager,cart);
        var ready=new Cart(customer,null,items,null,fee.quoteId(),"CASH","310.00",null,review.previewId(),null);
        long id=sales.checkout(manager,UUID.randomUUID(),ready).body().deliveryId();
        long count=db.queryForObject("select count(*) from stock_movements",Long.class);
        var intent=UUID.randomUUID();
        var assign=new Change(0L,"ASSIGNED",first.id(),null);
        dispatch.change(manager,id,intent,assign);
        assertThat(dispatch.change(manager,id,intent,assign).replay()).isTrue();
        assertThatThrownBy(()->dispatch.change(manager,id,UUID.randomUUID(),assign)).hasMessage("STALE_VERSION");
        var pickup=new Change(1L,"OUT_FOR_DELIVERY",null,null);
        assertThatThrownBy(()->dispatch.change(second,id,UUID.randomUUID(),pickup)).hasMessage("NOT_FOUND");
        assertThatThrownBy(()->dispatch.change(first,id,UUID.randomUUID(),new Change(1L,"DELIVERED",null,null)))
            .hasMessage("INVALID_TRANSITION");
        dispatch.change(first,id,UUID.randomUUID(),pickup);
        assertThatThrownBy(()->dispatch.change(first,id,UUID.randomUUID(),new Change(2L,"FAILED",null," ")))
            .hasMessage("VALIDATION_FAILED");
        dispatch.change(first,id,UUID.randomUUID(),new Change(2L,"FAILED",null,"Shop shut"));
        assertThatThrownBy(()->dispatch.get(first,id)).hasMessage("NOT_FOUND");
        assertThat(stock(key)).isEqualTo(9);
        assertThat(db.queryForObject("select count(*) from stock_movements",Long.class)).isEqualTo(count);
        dispatch.change(manager,id,UUID.randomUUID(),new Change(3L,"PENDING",null,null));
        assertThat(dispatch.get(manager,id).driverId()).isNull();
        dispatch.change(manager,id,UUID.randomUUID(),new Change(4L,"ASSIGNED",second.id(),null));
        dispatch.change(second,id,UUID.randomUUID(),new Change(5L,"OUT_FOR_DELIVERY",null,null));
        dispatch.change(second,id,UUID.randomUUID(),new Change(6L,"DELIVERED",null,null));
        assertThatThrownBy(()->dispatch.get(second,id)).hasMessage("NOT_FOUND");
        assertThat(dispatch.get(manager,id).state()).isEqualTo("DELIVERED");
        assertThat(db.queryForList("select next_state from delivery_events where delivery_id=? order by id",String.class,id))
            .containsExactly("PENDING","ASSIGNED","OUT_FOR_DELIVERY","FAILED","PENDING","ASSIGNED","OUT_FOR_DELIVERY","DELIVERED");
        assertThat(db.queryForObject("select count(*) from stock_movements",Long.class)).isEqualTo(count);
        reconcile();
    }
}
