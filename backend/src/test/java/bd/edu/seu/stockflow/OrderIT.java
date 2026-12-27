package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.platform.web.Rejection;
import bd.edu.seu.stockflow.purchasing.application.Orders;
import bd.edu.seu.stockflow.purchasing.application.Orders.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.*;

class OrderIT extends ShopFixture {
    @Autowired Orders orders;
    @Test
    void approvalDoesNotReceive() {
        var supplier=db.queryForObject("""
            insert into suppliers(company,phone,contact,lead_days) values('Demo','Test','Demo',2) returning id
            """,Long.class);
        var a=sku();var b=sku();
        var actor=user(Role.MANAGER);
        var draft=new Draft(supplier,"demo-14",List.of(new Line(a.variantId(),2,"150.00"),
            new Line(b.variantId(),1,"300.00")),"1.01","5.01",null);
        var row=orders.draft(actor,draft);
        assertThat(row.items()).extracting(Item::freightShare).containsExactly("2.51","2.50");
        assertThat(row.items()).extracting(Item::discountShare).containsExactly("0.51","0.50");
        assertThatThrownBy(()->orders.draft(actor,draft)).isInstanceOf(Rejection.class).hasMessage("DUPLICATE_REFERENCE");
        var approved=orders.update(actor,row.id(),new Change(row.version(),"ORDERED",null));
        assertThat(approved.state()).isEqualTo("ORDERED");
        assertThat(approved.due()).isEqualTo("0.00");
        assertThat(stock(a)).isZero();
        assertThat(stock(b)).isZero();
        assertThatThrownBy(()->orders.update(actor,row.id(),new Change(row.version(),"ORDERED",null)))
                .isInstanceOf(Rejection.class).hasMessage("STALE_VERSION");
        reconcile();
    }
}
