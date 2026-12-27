package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.finance.application.Payments;
import bd.edu.seu.stockflow.finance.application.Payments.*;
import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.purchasing.application.*;
import bd.edu.seu.stockflow.sales.application.*;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.*;

class PaymentsIT extends ShopFixture {
    @Autowired Payments payments;
    @Autowired Quotes quotes;
    @Autowired SalesService sales;
    @Autowired SaleRead read;
    @Autowired Orders orders;
    @Autowired Receiving receiving;

    private Request collect(long id,String amount,String method,String ref){
        return new Request("IN",method,amount,ref,List.of(new Allocation(id,null,amount)));
    }
    @Test
    void settleOnce() {
        long buyer=db.queryForObject("insert into customers(name,type,credit_limit) values('Test','RETAIL',1000) returning id",Long.class);
        var till=user(Role.CASHIER);
        var key=sku();
        open(key,10,till.id());
        var cart=new Cart(buyer,null,List.of(new Item(key.variantId(),2,null)),null,null,"CASH","77.00",null,null,null);
        var preview=quotes.preview(till,cart);
        var body=new Cart(buyer,null,cart.items(),null,null,"CASH","77.00",null,preview.previewId(),null);
        var sale=sales.checkout(till,UUID.randomUUID(),body).body();
        assertThat(sale.due()).isEqualTo("383.00");
        var pay=collect(sale.id(),"383.00","BANK","DEMO-22");
        var intent=UUID.randomUUID();
        var other=user(Role.CASHIER);
        assertThatThrownBy(()->payments.collect(other,intent,pay)).hasMessage("NOT_FOUND");
        assertThatThrownBy(()->payments.collect(till,intent,collect(sale.id(),"383.01","CASH",null))).hasMessage("OVERPAYMENT");
        var paid=payments.collect(till,intent,pay);
        assertThat(payments.collect(till,intent,pay).body()).isEqualTo(paid.body());
        assertThat(read.get(till,sale.id()).due()).isEqualTo("0.00");
        assertThat(read.get(till,sale.id()).snapshot().quote().due()).isEqualTo("383.00");
        var another=sales.checkout(till,UUID.randomUUID(),body).body();
        assertThatThrownBy(()->payments.collect(till,UUID.randomUUID(),collect(another.id(),"383.00","BANK","DEMO-22")))
            .hasMessage("DUPLICATE_REFERENCE");
        payments.collect(till,UUID.randomUUID(),collect(another.id(),"200.00","BKASH","TEST-BK"));
        payments.collect(till,UUID.randomUUID(),collect(another.id(),"183.00","NAGAD","TEST-NG"));
        assertThat(read.get(till,another.id()).due()).isEqualTo("0.00");
    }

    @Test
    void supplierDisbursement(){
        long supplier=db.queryForObject("""
            insert into suppliers(company,contact,phone,lead_days) values('Supplier','Demo','Test',3) returning id
            """,Long.class);
        var actor=user(Role.MANAGER);var item=sku();
        var order=orders.draft(actor,new Orders.Draft(supplier,"PO-22",List.of(new Orders.Line(item.variantId(),1,"150.00")),null,null,null));
        orders.update(actor,order.id(),new Orders.Change(0L,"ORDERED",null));
        receiving.post(actor,order.id(),UUID.randomUUID(),new Receiving.Request(item.warehouseId(),
            List.of(new Receiving.Item(order.items().getFirst().id(),1))));
        var pay=new Request("OUT","CASH","100.00",null,List.of(new Allocation(null,order.id(),"100.00")));
        payments.collect(actor,UUID.randomUUID(),pay);
        assertThat(orders.get(order.id()).due()).isEqualTo("50.00");
    }
}
