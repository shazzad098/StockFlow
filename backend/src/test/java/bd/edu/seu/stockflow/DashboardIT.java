package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.finance.application.Payments;
import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.purchasing.application.*;
import bd.edu.seu.stockflow.reporting.application.Overview;
import bd.edu.seu.stockflow.sales.application.*;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.*;

class DashboardIT extends ShopFixture {
    @Autowired Overview overview;
    @Autowired Payments payments;
    @Autowired SalesService sales;
    @Autowired Quotes quotes;
    @Autowired Receiving receiving;
    @Autowired Orders orders;

    @Test
    void receiptAndCollectionAreNotSales(){
        var before=overview.dashboard(null,null);
        var manager=user(Role.MANAGER);
        var variant=sku();
        db.update("update product_variants set minimum_stock=4 where id=?",variant.variantId());
        assertThat(overview.dashboard(null,null).zeroStock()).isEqualTo(before.zeroStock()+1);
        long supplier=db.queryForObject("""
            insert into suppliers(company,contact,phone,lead_days) values('Supply','Name','Test',4) returning id
            """,Long.class);
        var po=orders.draft(manager,new Orders.Draft(supplier,"DASH",List.of(new Orders.Line(variant.variantId(),6,"150.00")),null,null,null));
        orders.update(manager,po.id(),new Orders.Change(0L,"ORDERED",null));
        receiving.post(manager,po.id(),UUID.randomUUID(),new Receiving.Request(variant.warehouseId(),
                List.of(new Receiving.Item(po.items().getFirst().id(),6))));
        long customer=db.queryForObject("insert into customers(name,type,credit_limit) values('Demo','RETAIL',500) returning id",Long.class);
        var cart=new Cart(customer,null,List.of(new Item(variant.variantId(),2,"10.00")),"20.00",null,"CASH","100.00",null,null,null);
        var preview=quotes.preview(manager,cart);
        var result=sales.checkout(manager,UUID.randomUUID(),new Cart(customer,null,cart.items(),"20.00",null,"CASH",
                "100.00",null,preview.previewId(),null)).body();
        var posted=overview.dashboard(null,null);
        assertThat(posted.products()).isEqualTo(before.products()+1);
        assertThat(posted.customers()).isEqualTo(before.customers()+1);
        assertThat(posted.suppliers()).isEqualTo(before.suppliers()+1);
        assertThat(posted.invoices()).isEqualTo(before.invoices()+1);
        assertThat(posted.lowStock()).isEqualTo(before.lowStock()+1);
        assertThat(posted.zeroStock()).isEqualTo(before.zeroStock());
        assertThat(delta(posted.netSales(),before.netSales())).isEqualByComparingTo("430");
        assertThat(delta(posted.purchases(),before.purchases())).isEqualByComparingTo("900");
        assertThat(delta(posted.receivables(),before.receivables())).isEqualByComparingTo("330");
        assertThat(delta(posted.payables(),before.payables())).isEqualByComparingTo("900");
        payments.collect(manager,UUID.randomUUID(),new Payments.Request("IN","CASH","330.00",null,
            List.of(new Payments.Allocation(result.id(),null,"330.00"))));
        var after=overview.dashboard(null,null);
        assertThat(after.netSales()).isEqualTo(posted.netSales());
        assertThat(after.receivables()).isEqualTo(before.receivables());
        assertThat(overview.dashboard(LocalDate.of(2000,1,1),LocalDate.of(2000,1,1)).netSales()).isEqualTo("0.00");
    }
    private BigDecimal delta(String a,String b){return new BigDecimal(a).subtract(new BigDecimal(b));}
}
