package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.dispatch.application.Destinations;
import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.sales.application.*;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.*;

class DeliverySaleIT extends ShopFixture {
    @Autowired Destinations destinations;
    @Autowired Quotes quotes;
    @Autowired SalesService sales;

    @Test
    void approvedFeeAndFrozenAddress() {
        var manager=user(Role.MANAGER);
        var till=user(Role.CASHIER);
        var key=sku();open(key,10,manager.id());
        long buyer=db.queryForObject("insert into customers(name,type,credit_limit) values('Buyer','RETAIL',1000) returning id",Long.class);
        long address=db.queryForObject("""
           insert into customer_addresses(customer_id,label,address,area,city,latitude,longitude)
             values(?,'Main','Old Lane','North','Demo',23.8,90.4) returning id
           """,Long.class,buyer);
        var fee=new Destinations.Request(address,"MANUAL","80.00");
        assertThatThrownBy(()->destinations.quote(till,fee)).hasMessage("FORBIDDEN");
        var approved=destinations.quote(manager,fee);
        assertThat(destinations.quote(till,new Destinations.Request(address,"APPROVED",null)).quoteId()).isEqualTo(approved.quoteId());
        var items=List.of(new Item(key.variantId(),4,"20.00"));
        var input=new Cart(buyer,null,items,"40.00",approved.quoteId(),"CASH","600.00",null,null,null);
        try {
            db.update("update settings set value_json=jsonb_build_object('percent','5.00') where key='vat'");
            var preview=quotes.preview(manager,input);
            var body=new Cart(buyer,null,items,"40.00",approved.quoteId(),"CASH","600.00",null,preview.previewId(),null);
            var intent=UUID.randomUUID();
            var sale=sales.checkout(manager,intent,body).body();
            assertThat(sale.total()).isEqualTo("983.00");
            assertThat(sale.due()).isEqualTo("383.00");
            assertThat(sale.deliveryId()).isNotNull();
            assertThat(stock(key)).isEqualTo(6);
            db.update("update customer_addresses set address='New Lane',version=version+1 where id=?",address);
            assertThat(db.queryForObject("select address_snapshot->>'address' from deliveries where id=?",String.class,
                    sale.deliveryId())).isEqualTo("Old Lane");
            assertThat(sales.checkout(manager,intent,body).body().deliveryId()).isEqualTo(sale.deliveryId());
            assertThatThrownBy(()->quotes.preview(manager,input)).hasMessage("QUOTE_EXPIRED");
            assertThat(db.queryForObject("select count(*) from delivery_events where delivery_id=?",Integer.class,sale.deliveryId())).isOne();
            reconcile();
        } finally {
            db.update("update settings set value_json=jsonb_build_object('percent','0.00') where key='vat'");
        }
    }
}
