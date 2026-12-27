package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.sales.domain.Pricing;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import bd.edu.seu.stockflow.platform.web.Rejection;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class PricingTest {
    private final Map<Long,Product> products=Map.of(18L,new Product(18,"OSA-018","18 W","230.00",10),
            5L,new Product(5,"OSA-005","5 W","230.00",10));
    Cart cart(List<Item> items,String invoice,String paid){
        return Pricing.normalize(new Cart(1L,1L,items,invoice,null,"CASH",paid,null,null,null));
    }
    Quote price(Cart cart,boolean manager) {
        return Pricing.price(cart,products,new BigDecimal("5"),new BigDecimal("80"),
                new BigDecimal("617.00"),new BigDecimal("1000.00"),manager);
    }
    @Test
    void bdtFixtureAndLimit() {
        var items=List.of(new Item(18,4,"20.00"));
        var quote=price(cart(items,"40.00","600.00"),true);
        assertThat(quote.total()).isEqualTo("983.00");
        assertThat(quote.net()).isEqualTo("860.00");
        assertThat(quote.vat()).isEqualTo("43.00");
        assertThat(quote.due()).isEqualTo("383.00");
        assertThatThrownBy(()->price(cart(items,"40.00","599.99"),true)).hasMessage("CREDIT_LIMIT");
        assertThatThrownBy(()->price(cart(items,"40.00","600.00"),false)).hasMessage("FORBIDDEN");
        assertThatThrownBy(()->price(cart(items,"40.00","983.01"),true)).hasMessage("VALIDATION_FAILED");
    }
    @Test
    void finalCentAndDuplicates() {
        var cart=cart(List.of(new Item(18,1,null),new Item(5,2,null),new Item(18,1,null)),"0.01","1000.00");
        var quote=price(cart,true);
        assertThat(quote.lines()).extracting(Line::allocatedDiscount).containsExactly("0.01","0.00");
        assertThat(quote.lines()).extracting(Line::quantity).containsExactly(2,2);
        assertThat(quote.lines()).extracting(Line::variantId).containsExactly(5L,18L);
    }
    @Test
    void invalidInput() {
        for(int count:List.of(0,-1))assertThatThrownBy(()->cart(List.of(new Item(18,count,null)),null,null))
                .isInstanceOf(Rejection.class);
        assertThatThrownBy(()->cart(List.of(new Item(18,Integer.MAX_VALUE,null),new Item(18,1,null)),null,null))
                .isInstanceOf(Rejection.class);
        assertThatThrownBy(()->price(cart(List.of(new Item(18,1,"230.01")),null,null),true))
                .isInstanceOf(Rejection.class);
        assertThatThrownBy(()->cart(List.of(new Item(18,1,"-1.00")),null,null)).isInstanceOf(Rejection.class);
        assertThatThrownBy(()->cart(List.of(new Item(18,1,"1.00"),new Item(18,1,"2.00")),null,null))
                .isInstanceOf(Rejection.class);
    }
}
