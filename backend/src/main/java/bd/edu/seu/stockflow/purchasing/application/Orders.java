package bd.edu.seu.stockflow.purchasing.application;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.domain.*;
import bd.edu.seu.stockflow.platform.web.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Orders {
    public record Line(@Positive long variantId,@Positive int quantity,@NotNull String unitCost) {}
    public record Draft(@Positive long supplierId,@NotBlank String supplierInvoiceNo,@NotEmpty List<@NotNull @Valid Line> items,
                        String discount,String freight,LocalDate promisedOn) {}
    public record Change(@NotNull Long version,String state,@Valid Draft draft) {}
    public record Item(long id,long variantId,String sku,int quantity,int received,int remaining,
                       String unitCost,String discountShare,String freightShare) {}
    public record Order(long id,long version,long supplierId,String supplier,String supplierInvoiceNo,
                        String state,String discount,String freight,LocalDate promisedOn,List<Item> items,
                        String landedTotal,String due) {}

    private final JdbcTemplate db;
    private final Clock clock;
    public Orders(JdbcTemplate db,Clock clock) {this.db=db;this.clock=clock;}

    private static final String FROM=" from purchases p join suppliers s on s.id=p.supplier_id";
    private static final String COLUMNS="""
        p.*,s.company,coalesce((select sum(landed_total) from receipts r where r.purchase_id=p.id),0.00) landed, coalesce((select sum(amount) from payment_allocations where purchase_id=p.id),0.00) settled
        """;

    private Order order(ResultSet r,int index) throws SQLException {
        long id=r.getLong("id");
        var lines=db.query("""
            select l.*,v.sku,coalesce((select sum(ri.qty) from receipt_items ri where ri.purchase_item_id=l.id),0) received
            from purchase_items l join product_variants v on v.id=l.variant_id where purchase_id=? order by l.id
            """,(row,i)->new Item(row.getLong("id"),row.getLong("variant_id"),row.getString("sku"),row.getInt("qty"),
                row.getInt("received"),row.getInt("qty")-row.getInt("received"),row.getString("unit_cost"),
                row.getString("discount_share"),row.getString("freight_share")),id);
        return new Order(id,r.getLong("version"),r.getLong("supplier_id"),r.getString("company"),
                r.getString("supplier_invoice_no"),r.getString("state"),r.getString("discount"),r.getString("freight"),
                r.getObject("promised_on",LocalDate.class),lines,r.getString("landed"),r.getBigDecimal("landed").subtract(r.getBigDecimal("settled")).toPlainString());
    }

    public Order get(long id) {
        return db.query("select "+COLUMNS+FROM+" where p.id=?",this::order,id).stream().findFirst().orElseThrow(Rejection::missing);
    }

    public PageResponse<Order> list(PageResponse.Window window,Long supplierId,String state,LocalDate from,LocalDate to) {
        if(from!=null&&to!=null&&from.isAfter(to))throw PageResponse.Window.invalidFilter();
        var filter=new Queries(db).optional("p.supplier_id=?",supplierId).optional("p.state=?",state);
        if(from!=null) filter.and("p.created_at>=?",from.atStartOfDay(clock.getZone()).toOffsetDateTime());
        if(to!=null) filter.and("p.created_at<?",to.plusDays(1).atStartOfDay(clock.getZone()).toOffsetDateTime());
        return filter.page(window,COLUMNS,FROM,"p.id desc",this::order);
    }

    @Transactional
    public Order draft(Actor by,Draft draft) {return write(by,null,draft);}

    private Order write(Actor actor,Long id,Draft draft) {
        var discount=Money.payable(Objects.requireNonNullElse(draft.discount(),"0.00"));
        var freight=Money.payable(Objects.requireNonNullElse(draft.freight(),"0.00"));
        String reference=draft.supplierInvoiceNo().strip().toUpperCase(Locale.ROOT);
        if(db.queryForList("select id from suppliers where id=? and active for share",draft.supplierId()).isEmpty())
            throw Rejection.invalid();
        var lines=draft.items();
        if(lines.isEmpty()||lines.stream().map(Line::variantId).distinct().count()!=lines.size())throw Rejection.invalid();
        List<BigDecimal> values=lines.stream().map(line->Money.cost(line.unitCost())
                .multiply(BigDecimal.valueOf(line.quantity())).setScale(2,RoundingMode.HALF_UP)).toList();
        var discounts=Shares.split(values,discount,true);
        var charges=Shares.split(values,freight,false);
        try {
            if(id==null) id=db.queryForObject("""
                insert into purchases(supplier_id,supplier_invoice_no,state,discount,freight,promised_on,created_by)
                values(?,?,'DRAFT',?,?,?,?) returning id
                """,Long.class,draft.supplierId(),reference,discount,freight,draft.promisedOn(),actor.id());
            else {
                db.update("""
                    update purchases set supplier_id=?,supplier_invoice_no=?,discount=?,freight=?,promised_on=?,
                    version=version+1,updated_at=now() where id=?
                    """,draft.supplierId(),reference,discount,freight,draft.promisedOn(),id);
                db.update("delete from purchase_items where purchase_id=?",id);
            }
        } catch(DuplicateKeyException e) {
            throw new Rejection(409,"DUPLICATE_REFERENCE","This supplier invoice is already registered.");
        }
        for(int i=0;i<lines.size();i++){
            var line=lines.get(i);
            if(line.quantity()<=0 || db.update("""
                insert into purchase_items(purchase_id,variant_id,qty,unit_cost,discount_share,freight_share)
                select ?,v.id,?,?,?,? from product_variants v join products p on v.product_id=p.id
                where v.id=? and v.active and p.active
                """,id,line.quantity(),Money.cost(line.unitCost()),discounts.get(i),charges.get(i),line.variantId())!=1)
                throw Rejection.invalid();
        }
        return get(id);
    }

    @Transactional
    public Order update(Actor actor,long id,Change body) {
        if(body.draft()!=null)db.queryForList("select id from suppliers where id=? for share",body.draft().supplierId());
        if(db.queryForList("select id from purchases where id=? for update",id).isEmpty())throw Rejection.missing();
        var previous=get(id);
        if(body.version()!=previous.version())throw Rejection.stale(previous.version());
        boolean draft=previous.state().equals("DRAFT");
        if(body.draft()!=null && draft && body.state()==null) return write(actor,id,body.draft());
        boolean approve=draft && "ORDERED".equals(body.state());
        boolean cancel=(draft||previous.state().equals("ORDERED"))&&"CANCELLED".equals(body.state());
        if(body.draft()!=null || !approve&&!cancel)throw new Rejection(409,"INVALID_TRANSITION","Order cannot change state.");
        db.update("""
            update purchases set state=?,ordered_at=case when ? then now() else ordered_at end,
            version=version+1,updated_at=now() where id=?
            """,body.state(),approve,id);
        return get(id);
    }
}
