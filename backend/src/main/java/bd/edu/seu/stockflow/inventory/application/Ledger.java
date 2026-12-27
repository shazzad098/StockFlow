package bd.edu.seu.stockflow.inventory.application;

import bd.edu.seu.stockflow.inventory.domain.*;
import bd.edu.seu.stockflow.platform.web.Rejection;
import jakarta.persistence.*;
import java.math.*;
import java.time.Clock;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class Ledger {
    private final EntityManager em;
    private final JdbcTemplate db;
    private final Clock clock;
    public Ledger(EntityManager em,JdbcTemplate db,Clock clock) {this.em=em;this.db=db;this.clock=clock;}

    public record Locked(StockKey key,long id,int available,BigDecimal cost) {}
    public long warehouse(Long id) {
        var result=id==null?db.queryForList("select id from warehouses where is_default",Long.class)
                :db.queryForList("select id from warehouses where id=?",Long.class,id);
        if(result.size()!=1)throw Rejection.invalid();
        return result.getFirst();
    }

    // All writers lock variants first, then warehouse/SKU pairs in a single global order.
    public Map<StockKey,Locked> lock(Collection<StockKey> requested) {
        var keys=new TreeSet<>(requested);
        if(keys.isEmpty())throw Rejection.invalid();
        for(long variant:keys.stream().map(StockKey::variantId).distinct().sorted().toList()) {
            if(db.queryForList("select id from product_variants where id=? for update",variant).isEmpty())
                throw Rejection.missing();
        }
        Map<StockKey,Locked> balances=new LinkedHashMap<>();
        for(var key:keys){
            var row=em.createQuery("select b from Balance b where b.warehouseId=:w and b.variantId=:v",Balance.class)
                    .setParameter("w",key.warehouseId()).setParameter("v",key.variantId())
                    .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList().stream().findFirst().orElseThrow(Rejection::missing);
            balances.put(key,new Locked(key,row.id(),row.available(),row.cost()));
        }
        return Map.copyOf(balances);
    }

    private Balance row(Locked locked) {
        var row=em.find(Balance.class,locked.id(),LockModeType.PESSIMISTIC_WRITE);
        if(row==null || !row.key().equals(locked.key()))throw Rejection.invalid();
        return row;
    }

    public void opening(Locked locked,int quantity,BigDecimal cost,long actor) {
        var row=row(locked);
        if(row.available()!=0 || !db.queryForList("select 1 from stock_movements where inventory_id=? limit 1",row.id()).isEmpty())
            throw new Rejection(409,"INVALID_TRANSITION","Opening balance already recorded.");
        row.receive(quantity,cost.multiply(BigDecimal.valueOf(quantity)),clock.instant());
        append(row,quantity,cost,"OPENING","INVENTORY",row.id(),actor);
    }

    public void receive(Locked locked,int quantity,BigDecimal total,long receiptItem,long actor) {
        var row=row(locked);
        if(db.queryForList("""
            select 1 from receipt_items l join receipts r on r.id=l.receipt_id
            join purchase_items p on p.id=l.purchase_item_id where l.id=? and p.variant_id=? and r.warehouse_id=?
            and l.qty=? and l.total=? and r.received_by=?
            """,receiptItem,row.key().variantId(),row.key().warehouseId(),quantity,total,actor).isEmpty())
            throw Rejection.invalid();
        row.receive(quantity,total,clock.instant());
        append(row,quantity,total.divide(BigDecimal.valueOf(quantity),6,RoundingMode.HALF_UP),
                "RECEIPT","RECEIPT_ITEM",receiptItem,actor);
    }

    public void sell(Locked locked,int quantity,long saleItem,long actor) {
        var row=row(locked);
        if(db.queryForList("""
            select 1 from sale_items l join sales s on s.id=l.sale_id
            where l.id=? and l.variant_id=? and s.warehouse_id=? and l.qty=? and s.cashier_id=?
            """,saleItem,row.key().variantId(),row.key().warehouseId(),quantity,actor).isEmpty())throw Rejection.invalid();
        row.deduct(quantity,clock.instant());
        append(row,-quantity,row.cost(),"SALE","SALE_ITEM",saleItem,actor);
    }

    private void append(Balance row,int delta,BigDecimal unitCost,String reason,String type,long source,long actor) {
        em.flush();
        db.update("""
            insert into stock_movements(inventory_id,delta,balance_after,reason,unit_cost,source_type,source_line_id,actor_id,occurred_at)
            values(?,?,?,?,?,?,?,?,?)
            """,row.id(),delta,row.available(),reason,unitCost,type,source,actor,java.sql.Timestamp.from(clock.instant()));
    }
}
