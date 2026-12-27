package bd.edu.seu.stockflow.inventory.domain;

import bd.edu.seu.stockflow.platform.persistence.CreatedEntity;
import bd.edu.seu.stockflow.platform.web.Rejection;
import jakarta.persistence.*;
import java.math.*;
import java.time.Instant;
import java.util.Map;

@Entity
@Table(name="inventory")
public class Balance extends CreatedEntity {
    private long warehouseId;
    private long variantId;
    private int onHand;
    @Column(precision=18,scale=6) private BigDecimal avgCost;
    @Version private long version;
    private Instant updatedAt;

    protected Balance() {}

    public int available() {return onHand;}
    public BigDecimal cost() {return avgCost;}
    public StockKey key() {return new StockKey(warehouseId,variantId);}

    public void require(int quantity) {
        if(quantity<=0)throw Rejection.invalid();
        if(quantity>onHand)throw new Rejection(409,"INSUFFICIENT_STOCK","Only "+onHand+" units remain.",
            Map.of("available",onHand,"variantId",variantId,"requested",quantity));
    }

    public void receive(int quantity,BigDecimal landed,Instant time) {
        if(quantity<=0 || landed.signum()<0 || quantity>Integer.MAX_VALUE-onHand)throw Rejection.invalid();
        var value=avgCost.multiply(BigDecimal.valueOf(onHand)).add(landed);
        onHand+=quantity;
        avgCost=value.divide(BigDecimal.valueOf(onHand),6,RoundingMode.HALF_UP);
        updatedAt=time;
    }

    public void deduct(int quantity,Instant time) {
        require(quantity);
        onHand-=quantity;
        updatedAt=time;
    }
}
