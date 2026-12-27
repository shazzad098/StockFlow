package bd.edu.seu.stockflow.reporting.application;

import bd.edu.seu.stockflow.platform.web.PageResponse;
import bd.edu.seu.stockflow.platform.domain.Money;
import java.math.BigDecimal;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class Overview {
    public record Dashboard(LocalDate from,LocalDate to,Instant refreshedAt,String netSales,String purchases,
        String monthlySales,String receivables,String payables,long lowStock,long zeroStock,
        long pendingDeliveries,long products,long customers,long suppliers,long invoices) {}
    private final Clock clock;
    private final JdbcTemplate db;
    public Overview(Clock clock,JdbcTemplate db){this.clock=clock;this.db=db;}

    private long count(String text,Object... values) {return db.queryForObject(text,Long.class,values);}
    private String money(String text,Object... values) {
        return Money.format(db.queryForObject(text,BigDecimal.class,values));
    }
    private OffsetDateTime start(LocalDate date){return date.atStartOfDay(clock.getZone()).toOffsetDateTime();}

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Dashboard dashboard(LocalDate from,LocalDate to) {
        var today=LocalDate.now(clock);
        if(to==null)to=today;
        if(from==null)from=to;
        if(from.isAfter(to)||to.getYear()>9998)throw PageResponse.Window.invalidFilter();
        var left=start(from);
        var right=start(to.plusDays(1));
        var month=to.withDayOfMonth(1);
        String net="""
            select coalesce(sum(subtotal-line_discount-invoice_discount),0)
            from sales where posted_at>=? and posted_at<?
            """;
        String stock="""
            select count(*) from inventory i join product_variants v on i.variant_id=v.id
            join products p on v.product_id=p.id where v.active and p.active
            """;
        // Period flows and current outstanding balances are independent aggregates.
        return new Dashboard(from,to,clock.instant(),money(net,left,right),
             money("select coalesce(sum(landed_total),0) from receipts where received_at>=? and received_at<?",left,right),
             money(net,start(month),start(month.plusMonths(1))),
             money("""
                 select coalesce((select sum(total) from sales),0)-
                        coalesce((select sum(amount) from payment_allocations where sale_id is not null),0)
                 """),
             money("""
                 select coalesce((select sum(landed_total) from receipts),0)-
                        coalesce((select sum(amount) from payment_allocations where purchase_id is not null),0)
                 """),
             count(stock+" and on_hand>0 and on_hand<=minimum_stock"),count(stock+" and on_hand=0"),
             count("select count(*) from deliveries where state='PENDING'"),
             count("select count(*) from products where active"),count("select count(*) from customers where active"),
             count("select count(*) from suppliers where active"),
             count("select count(*) from sales where posted_at>=? and posted_at<?",left,right));
    }
}
