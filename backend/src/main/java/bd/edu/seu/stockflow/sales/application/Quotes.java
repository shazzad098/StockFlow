package bd.edu.seu.stockflow.sales.application;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.inventory.application.Ledger;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.web.Rejection;
import bd.edu.seu.stockflow.sales.domain.Pricing;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Quotes {
    private final JdbcTemplate db;
    private final Ledger ledger;
    private final Intents intents;
    private final Clock clock;
    public Quotes(JdbcTemplate db,Ledger ledger,Intents intents,Clock clock) {
        this.db=db;this.ledger=ledger;this.intents=intents;this.clock=clock;
    }

    public record Preview(String previewId,Instant expiresAt,Quote quote) {}
    public record Buyer(String name,String phone,String type,BigDecimal limit,BigDecimal outstanding) {}
    public record Rated(Quote quote,String fingerprint,BigDecimal rate) {}

    public Buyer buyer(Cart cart,boolean lock) {
        if(cart.customerId()==null) {
            if(cart.deliveryQuoteId()!=null)throw Rejection.invalid();
            return new Buyer("Walk-in",null,"RETAIL",BigDecimal.ZERO,BigDecimal.ZERO);
        }
        long id=cart.customerId();
        if(lock && db.queryForList("select id from customers where id=? for update",id).isEmpty())throw Rejection.missing();
        return db.query("""
            select name,phone,type,credit_limit,coalesce((select sum(s.total-coalesce(
                (select sum(a.amount) from payment_allocations a where a.sale_id=s.id),0))
                from sales s where s.customer_id=c.id),0) debt from customers c where id=? and active
            """,(r,n)->new Buyer(r.getString("name"),r.getString("phone"),r.getString("type"),
                r.getBigDecimal("credit_limit"),r.getBigDecimal("debt")),id).stream().findFirst().orElseThrow(Rejection::missing);
    }

    private record Basket(long warehouse,Long customer,String tier,List<Item> items,String discount,Long delivery) {}
    private String cartHash(Cart cart,long warehouse) {
        return intents.hash(new Basket(warehouse,cart.customerId(),cart.tier(),cart.items(),cart.invoiceDiscount(),cart.deliveryQuoteId()));
    }

    public Rated rate(Actor actor,Cart cart,Buyer customer,long warehouse,boolean posting) {
        boolean wholesale=cart.tier().equals("WHOLESALE");
        if(wholesale&&!actor.manages()&&!customer.type().equals("WHOLESALE"))throw Rejection.forbidden();
        var products=new TreeMap<Long,Product>();
        var versions=new ArrayList<String>();
        for(var item:cart.items()) {
            var found=db.query("""
                select v.*,p.name,p.version product_version,i.on_hand from product_variants v
                join products p on p.id=v.product_id join inventory i on i.variant_id=v.id
                where v.id=? and i.warehouse_id=? and p.active and v.active
                """+(posting?" for share of p":""),(r,n)->{
                    versions.add(r.getLong("version")+"-"+r.getLong("product_version"));
                    return new Product(r.getLong("id"),r.getString("sku"),r.getString("name")+" "+r.getString("label"),
                        r.getString(wholesale?"wholesale_price":"retail_price"),r.getInt("on_hand"));
                },item.variantId(),warehouse);
            if(found.isEmpty())throw Rejection.missing();
            products.put(item.variantId(),found.getFirst());
        }
        BigDecimal rate=db.queryForObject("select (value_json->>'percent')::numeric from settings where key='vat'"+
                (posting?" for share":""),BigDecimal.class);
        BigDecimal fee=BigDecimal.ZERO;
        if(cart.deliveryQuoteId()!=null) {
            fee=db.queryForList("""
               select q.fee from delivery_quotes q join customer_addresses a on a.id=q.address_id
               where q.id=? and a.customer_id=? and q.expires_at>? and q.approved_by is not null
               and (q.address_snapshot->>'version')::bigint=a.version
               """+(posting?" for share of q,a":""),BigDecimal.class,cart.deliveryQuoteId(),cart.customerId(),
               Timestamp.from(clock.instant())).stream().findFirst().orElseThrow(
                    ()->new Rejection(422,"QUOTE_EXPIRED","Request a new delivery quote."));
        }
        
        String fingerprint=intents.hash(List.of(versions,rate,fee,products.values().stream().map(Product::price).toList()));
        if(posting && cart.previewId()!=null && db.queryForList("""
            select id from sale_previews where actor_id=? and reference=? and expires_at>?
                and price_snapshot->>'fingerprint'=?
            """,actor.id(),cart.previewId(),Timestamp.from(clock.instant()),fingerprint).isEmpty())
            throw new Rejection(409,"PRICE_CHANGED","Review current prices before confirming.");
        var quote=Pricing.price(cart,products,rate,fee,customer.outstanding(),customer.limit(),actor.manages());
        return new Rated(quote,fingerprint,rate);
    }

    @Transactional
    public Preview preview(Actor actor,Cart body) {
        if(!actor.sells())throw Rejection.forbidden();
        var cart=Pricing.normalize(body);
        if(body.paid()==null)cart=new Cart(cart.customerId(),cart.warehouseId(),cart.items(),cart.invoiceDiscount(),
                cart.deliveryQuoteId(),cart.method(),null,cart.providerRef(),null,cart.tier());
        long warehouse=ledger.warehouse(cart.warehouseId());
        var customer=buyer(cart,false);
        var rated=rate(actor,cart,customer,warehouse,false);
        String reference=UUID.randomUUID().toString();
        Instant expires=clock.instant().plusSeconds(300);
        db.update("""
            insert into sale_previews(actor_id,cart_hash,price_snapshot,expires_at,reference)
            values(?,?,?::jsonb,?,?)
            """,actor.id(),cartHash(cart,warehouse),intents.json(rated),Timestamp.from(expires),reference);
        return new Preview(reference,expires,rated.quote());
    }

    public void confirm(Actor actor,Cart cart,long warehouse,Rated rated) {
        if(cart.previewId()==null && cart.customerId()==null&&cart.deliveryQuoteId()==null
                && rated.quote().discount().equals("0.00")&&cart.tier().equals("RETAIL")) return;
        if(cart.previewId()==null || db.queryForList("""
            select id from sale_previews where actor_id=? and reference=? and cart_hash=? and expires_at>?
            and price_snapshot->>'fingerprint'=?
            """,actor.id(),cart.previewId(),cartHash(cart,warehouse),Timestamp.from(clock.instant()),rated.fingerprint()).isEmpty())
            throw new Rejection(409,"PRICE_CHANGED","Review current prices before confirming.");
    }
}
