package bd.edu.seu.stockflow.purchasing.application;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.inventory.application.Ledger;
import bd.edu.seu.stockflow.inventory.domain.StockKey;
import bd.edu.seu.stockflow.platform.application.*;
import bd.edu.seu.stockflow.platform.web.Rejection;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Receiving {
    public record Item(@Positive long purchaseItemId,@Positive int quantity) {}
    public record Request(@Positive long warehouseId,@NotEmpty List<@NotNull @Valid Item> items) {}
    public record Remaining(long purchaseItemId,int quantity) {}
    public record Receipt(long receiptId,long purchaseId,String state,List<Remaining> remaining) {}
    private record Part(long id,StockKey key,int qty,BigDecimal value) {}
    private final JdbcTemplate db;
    private final Ledger ledger;
    private final Orders orders;
    private final Intents intents;
    private final Events events;

    public Receiving(JdbcTemplate db,Ledger ledger,Orders orders,Intents intents,Events events) {
        this.db=db;this.ledger=ledger;this.orders=orders;this.intents=intents;this.events=events;
    }

    @Transactional(rollbackFor=Exception.class)
    public Intents.Result<Receipt> post(Actor by,long order,UUID key,Request request) {
        if(!by.manages()) throw Rejection.forbidden();
        var lines=new TreeMap<Long,Integer>();
        for(var item:request.items()){
            if(item.quantity()<1 || lines.put(item.purchaseItemId(),item.quantity())!=null)throw Rejection.invalid();
        }
        if(lines.isEmpty()) throw Rejection.invalid();
        return intents.execute(by.id(),"RECEIVE/"+order,key,Map.of("warehouse",request.warehouseId(),"items",lines),
                Receipt.class,201,Receipt::receiptId,id->{
                    if(!by.manages()||db.queryForList("select id from receipts where purchase_id=? and id=?",order,id).isEmpty())
                        throw Rejection.forbidden();
                },()->receive(by.id(),order,request.warehouseId(),lines));
    }

    private Receipt receive(long by,long id,long warehouse,Map<Long,Integer> quantities) {
        ledger.warehouse(warehouse);
        if(db.queryForList("select id from purchases where id=? for update",id).isEmpty())throw Rejection.missing();
        db.queryForList("select id from purchase_items where purchase_id=? order by id for update",id);
        var order=orders.get(id);
        if(order.state().equals("RECEIVED"))throw excess();
        if(!Set.of("ORDERED","PARTIAL").contains(order.state()))
            throw new Rejection(409,"INVALID_TRANSITION","Approve the order first.");
        var parts=new ArrayList<Part>();
        var remaining=new ArrayList<Remaining>();
        for(var line:order.items()) {
            int qty=quantities.getOrDefault(line.id(),0);
            if(qty>line.remaining()) throw excess();
            if(qty<line.remaining())remaining.add(new Remaining(line.id(),line.remaining()-qty));
            if(qty==0)continue;
            var value=new BigDecimal(line.unitCost()).multiply(BigDecimal.valueOf(line.quantity()))
                    .setScale(2,RoundingMode.HALF_UP).add(new BigDecimal(line.freightShare()))
                    .subtract(new BigDecimal(line.discountShare()));
            // Differences of cumulative rounded shares carry every cent to the final receipt.
            var amount=prorate(value,line.received()+qty,line.quantity()).subtract(prorate(value,line.received(),line.quantity()));
            parts.add(new Part(line.id(),new StockKey(warehouse,line.variantId()),qty,amount));
        }
        if(parts.size()!=quantities.size())throw Rejection.invalid();
        var locks=ledger.lock(parts.stream().map(Part::key).toList());
        var landed=parts.stream().map(Part::value).reduce(BigDecimal.ZERO,BigDecimal::add);
        long receipt=db.queryForObject("""
            insert into receipts(purchase_id,warehouse_id,received_by,landed_total) values(?,?,?,?) returning id
            """,Long.class,id,warehouse,by,landed);
        for(var part:parts) {
            long source=db.queryForObject("""
                insert into receipt_items(purchase_id,receipt_id,purchase_item_id,qty,landed_cost,total)
                values(?,?,?,?,?,?) returning id
                """,Long.class,id,receipt,part.id(),part.qty(),
                    part.value().divide(BigDecimal.valueOf(part.qty()),6,RoundingMode.HALF_UP),part.value());
            ledger.receive(locks.get(part.key()),part.qty(),part.value(),source,by);
        }
        String state=remaining.isEmpty()?"RECEIVED":"PARTIAL";
        db.update("update purchases set state=?,version=version+1,updated_at=now() where id=?",state,id);
        events.audit(by,"RECEIVE","RECEIPT",receipt);
        return new Receipt(receipt,id,state,remaining);
    }

    private static BigDecimal prorate(BigDecimal amount,int count,int total) {
        return amount.multiply(BigDecimal.valueOf(count)).divide(BigDecimal.valueOf(total),2,RoundingMode.HALF_UP);
    }
    private static Rejection excess() {
        return new Rejection(422,"OVER_RECEIPT","Quantity exceeds the open order.");
    }
}
