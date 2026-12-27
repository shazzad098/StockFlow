package bd.edu.seu.stockflow.finance.application;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.application.*;
import bd.edu.seu.stockflow.platform.domain.Money;
import bd.edu.seu.stockflow.platform.web.Rejection;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Payments {
    public record Allocation(@Positive Long saleId,@Positive Long purchaseId,@NotNull String amount) {}
    public record Request(@NotBlank String direction,@NotBlank String method,@NotNull String amount,
                          String providerRef,@NotEmpty List<@Valid @NotNull Allocation> allocations) {}
    public record Receipt(long id,String amount,String direction,String method) {}
    private final JdbcTemplate db;
    private final Intents intents;
    private final Settlement settlement;
    private final Events events;
    public Payments(JdbcTemplate db,Intents intents,Settlement settlement,Events events){
        this.db=db;this.intents=intents;this.settlement=settlement;this.events=events;
    }

    private void authorize(Actor actor,boolean incoming,long id) {
        if(!actor.manages() && (!incoming||!actor.sells()))throw Rejection.forbidden();
        if(!actor.manages() && db.queryForList("select id from sales where id=? and cashier_id=?",id,actor.id()).isEmpty())
            throw Rejection.missing();
    }

    @Transactional(rollbackFor=Exception.class)
    public Intents.Result<Receipt> collect(Actor actor,UUID key,Request body) {
        if(!Set.of("IN","OUT").contains(body.direction()))throw Rejection.invalid();
        boolean incoming=body.direction().equals("IN");
        var amounts=new TreeMap<Long,BigDecimal>();
        for(var line:body.allocations()){
            Long id=incoming?line.saleId():line.purchaseId();
            if(id==null || line.saleId()!=null&&line.purchaseId()!=null)throw Rejection.invalid();
            var amount=Money.payable(line.amount());
            if(amount.signum()<=0||amounts.put(id,amount)!=null)throw Rejection.invalid();
        }
        if(amounts.isEmpty() || amounts.values().stream().reduce(BigDecimal.ZERO,BigDecimal::add)
                .compareTo(Money.payable(body.amount()))!=0)throw Rejection.invalid();
        var ref=body.providerRef()==null?"":body.providerRef().strip();
        return intents.execute(actor.id(),"PAYMENT",key,List.of(body.direction(),body.method(),ref,amounts),
                Receipt.class,201,Receipt::id,id->{
                    var targets=db.queryForList(incoming?"select sale_id from payment_allocations where payment_id=?":
                            "select purchase_id from payment_allocations where payment_id=?",Long.class,id);
                    for(var target:targets)authorize(actor,incoming,target);
                },()->post(actor,body,incoming,amounts));
    }

    private Receipt post(Actor actor,Request request,boolean incoming,SortedMap<Long,BigDecimal> amounts) {
        long first=amounts.firstKey();
        authorize(actor,incoming,first);
        var partners=db.queryForList(incoming?
                "select id from customers where id=(select customer_id from sales where id=?) for update":
                "select id from suppliers where id=(select supplier_id from purchases where id=?) for update",Long.class,first);
        if(partners.isEmpty())throw Rejection.missing();
        long partner=partners.getFirst();
        for(var entry:amounts.entrySet()) {
            long id=entry.getKey();
            authorize(actor,incoming,id);
            if(db.queryForList(incoming?"select id from sales where customer_id=? and id=? for update":
                    "select id from purchases where supplier_id=? and id=? for update",partner,id).isEmpty())
                throw Rejection.invalid();
            var balance=db.queryForObject(incoming?
                "select total-coalesce((select sum(amount) from payment_allocations where sale_id=s.id),0) from sales s where id=?":
                "select coalesce((select sum(landed_total) from receipts where purchase_id=?),0)-"+
                "coalesce((select sum(amount) from payment_allocations where purchase_id=?),0)",
                BigDecimal.class,incoming?new Object[]{id}:new Object[]{id,id});
            if(entry.getValue().compareTo(balance)>0)
                throw new Rejection(422,"OVERPAYMENT","Payment exceeds the open balance.");
        }
        long payment=settlement.record(actor.id(),request.direction(),incoming?partner:null,incoming?null:partner,
                request.method(),request.amount(),request.providerRef());
        amounts.forEach((id,value)->db.update("""
            insert into payment_allocations(payment_id,sale_id,purchase_id,amount) values(?,?,?,?)
            """,payment,incoming?id:null,incoming?null:id,value));
        events.audit(actor.id(),"PAYMENT","PAYMENT",payment);
        return new Receipt(payment,request.amount(),request.direction(),request.method());
    }
}
