package bd.edu.seu.stockflow.sales.application;

import bd.edu.seu.stockflow.finance.application.Settlement;
import bd.edu.seu.stockflow.dispatch.application.Destinations;
import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.inventory.application.Ledger;
import bd.edu.seu.stockflow.inventory.domain.StockKey;
import bd.edu.seu.stockflow.platform.application.*;
import bd.edu.seu.stockflow.platform.domain.Money;
import bd.edu.seu.stockflow.platform.web.Rejection;
import bd.edu.seu.stockflow.sales.domain.Pricing;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class SalesService {
    private final Destinations destinations;
    private final JdbcTemplate db;
    private final Ledger ledger;
    private final Intents intents;
    private final Settlement settlement;
    private final Events events;
    private final Quotes quotes;
    private final Clock clock;
    private final ApplicationEventPublisher publisher;

    public SalesService(JdbcTemplate db,Ledger ledger,Intents intents,Settlement settlement,Events events,
                        Quotes quotes,Clock clock,ApplicationEventPublisher publisher,Destinations destinations) {
        this.db=db;this.ledger=ledger;this.intents=intents;this.settlement=settlement;
        this.events=events;this.quotes=quotes;this.clock=clock;this.publisher=publisher;this.destinations=destinations;
    }

    public record Posted(long id,long invoiceId,String invoiceNumber,String subtotal,String discount,
            String vat,String deliveryFee,String total,String paid,String due,Long deliveryId,String pdfStatus,
            Map<Long,Integer> balances) {}
    public record InvoiceInserted(long id) {}
    public record Snapshot(String number,Instant issuedAt,String shop,String shopAddress,String buyer,String buyerPhone,
                           String cashier,String rate,Quote quote) {}

    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    public Intents.Result<Posted> checkout(Actor actor,UUID key,Cart body) {
        if(!actor.sells())throw Rejection.forbidden();
        var cart=Pricing.normalize(body);
        long warehouse=ledger.warehouse(cart.warehouseId());
        return intents.execute(actor.id(),"CHECKOUT",key,cart,Posted.class,201,Posted::id,id->{
            if(db.queryForList("select id from sales where id=? and (cashier_id=? or ?)",id,actor.id(),actor.manages()).isEmpty())
                throw Rejection.missing();
        },()->post(actor,warehouse,cart));
    }

    private Posted post(Actor actor,long warehouse,Cart cart) {
        var buyer=quotes.buyer(cart,true);
        var stock=ledger.lock(cart.items().stream().map(i->new StockKey(warehouse,i.variantId())).toList());
        for(var item:cart.items()) {
            var balance=stock.get(new StockKey(warehouse,item.variantId()));
            if(balance.available()<item.quantity())throw new Rejection(409,"INSUFFICIENT_STOCK",
                "Only "+balance.available()+" units remain.",Map.of("variantId",item.variantId(),
                    "available",balance.available(),"requested",item.quantity()));
        }
        var rated=quotes.rate(actor,cart,buyer,warehouse,true);
        quotes.confirm(actor,cart,warehouse,rated);
        var q=rated.quote();
        var now=clock.instant();
        long sale=db.queryForObject("""
            insert into sales(customer_id,cashier_id,warehouse_id,posted_at,subtotal,line_discount,invoice_discount,
               vat,delivery_fee,total,area_snapshot)
            values(?,?,?,?,?,?,?,?,?,?,(select address_snapshot->>'area' from delivery_quotes where id=?)) returning id
            """,Long.class,cart.customerId(),actor.id(),warehouse,Timestamp.from(now),Money.payable(q.subtotal()),
            Money.payable(q.lineDiscount()),Money.payable(q.invoiceDiscount()),Money.payable(q.vat()),
            Money.payable(q.deliveryFee()),Money.payable(q.total()),cart.deliveryQuoteId());
        var balances=new TreeMap<Long,Integer>();
        for(var line:q.lines()) {
            var locked=stock.get(new StockKey(warehouse,line.variantId()));
            long source=db.queryForObject("""
                insert into sale_items(sale_id,variant_id,sku_snapshot,label_snapshot,qty,unit_price,cost_at_sale,
                    line_discount,allocated_discount,vat,net_amount) values(?,?,?,?,?,?,?,?,?,?,?) returning id
                """,Long.class,sale,line.variantId(),line.sku(),line.label(),line.quantity(),Money.payable(line.unitPrice()),
                locked.cost(),Money.payable(line.lineDiscount()),Money.payable(line.allocatedDiscount()),
                Money.payable(line.vat()),Money.payable(line.netAmount()));
            ledger.sell(locked,line.quantity(),source,actor.id());
            balances.put(line.variantId(),locked.available()-line.quantity());
        }
        settlement.initial(actor.id(),cart.customerId(),sale,cart.method(),q.paid(),cart.providerRef());
        String number="SF-%06d".formatted(db.queryForObject("select nextval('invoice_numbers')",Long.class));
        var shop=db.queryForMap("select value_json->>'name' shop,value_json->>'address' address from settings where key='shop'");
        var snapshot=new Snapshot(number,now,(String)shop.get("shop"),(String)shop.get("address"),buyer.name(),buyer.phone(),
                actor.name(),rated.rate().toPlainString(),q);
        long invoice=db.queryForObject("""
            insert into invoices(sale_id,number,issued_at,snapshot_json) values(?,?,?,?::jsonb) returning id
            """,Long.class,sale,number,Timestamp.from(now),intents.json(snapshot));
        publisher.publishEvent(new InvoiceInserted(invoice));
        Long delivery=destinations.create(actor.id(),sale,cart.deliveryQuoteId());
        events.audit(actor.id(),"CHECKOUT","SALE",sale);
        events.queue("INVOICE_PDF",invoice);
        return new Posted(sale,invoice,number,q.subtotal(),q.discount(),q.vat(),q.deliveryFee(),q.total(),
                q.paid(),q.due(),delivery,"PENDING",balances);
    }
}
