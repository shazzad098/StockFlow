package bd.edu.seu.stockflow.sales.application;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.web.*;
import java.sql.*;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SaleRead {
    public record Sale(long id,long invoiceId,String invoiceNumber,String pdfStatus,String total,
                       String paid,String due,SalesService.Snapshot snapshot) {}
    private final JdbcTemplate db;
    private final Intents intents;
    private final Clock clock;
    public SaleRead(JdbcTemplate db,Intents intents,Clock clock){this.db=db;this.intents=intents;this.clock=clock;}

    private static final String FROM=" from sales s join invoices i on s.id=i.sale_id";
    private static final String COLUMNS="""
        s.id,i.id invoice_id,i.number,i.pdf_status,i.snapshot_json,s.total,
        coalesce((select sum(amount) from payment_allocations a where a.sale_id=s.id),0.00) paid
        """;
    private Sale sale(ResultSet row,int n) throws SQLException {
        return new Sale(row.getLong("id"),row.getLong("invoice_id"),row.getString("number"),
                row.getString("pdf_status"),row.getString("total"),row.getString("paid"),
                row.getBigDecimal("total").subtract(row.getBigDecimal("paid")).toPlainString(),
                intents.read(row.getString("snapshot_json"),SalesService.Snapshot.class));
    }

    public Sale get(Actor user,long id) {
        if(!user.sells())throw Rejection.forbidden();
        return db.query("select "+COLUMNS+FROM+" where s.id=? and (s.cashier_id=? or ?)",
            this::sale,id,user.id(),user.manages()).stream().findFirst().orElseThrow(Rejection::missing);
    }

    public PageResponse<Sale> list(Actor user,PageResponse.Window page,Long customerId,String q,LocalDate from,LocalDate to) {
        if(!user.sells())throw Rejection.forbidden();
        var filter=new Queries(db).optional("s.customer_id=?",customerId);
        if(!user.manages())filter.and("s.cashier_id=?",user.id());
        if(from!=null&&to!=null&&from.isAfter(to))throw PageResponse.Window.invalidFilter();
        if(from!=null)filter.and("s.posted_at>=?",from.atStartOfDay(clock.getZone()).toOffsetDateTime());
        if(to!=null)filter.and("s.posted_at<?",to.plusDays(1).atStartOfDay(clock.getZone()).toOffsetDateTime());
        if(q!=null)filter.and("position(lower(?) in lower(i.number))>0",q);
        return filter.page(page,COLUMNS,FROM,"s.posted_at desc,s.id desc",this::sale);
    }
}
