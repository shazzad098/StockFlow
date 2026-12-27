package bd.edu.seu.stockflow.inventory.application;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.web.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class StockRead {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Stock(long id,long warehouseId,long variantId,String sku,String name,int onHand,int minimumStock,
                        String status,String averageCost,long version) {}
    public record Movement(long id,Instant occurredAt,String actor,String reason,int delta,int balanceAfter,
                           String sourceType,long sourceLineId,String unitCost) {}
    private final JdbcTemplate db;
    private final Clock clock;
    public StockRead(JdbcTemplate db,Clock clock){this.db=db;this.clock=clock;}

    public PageResponse<Stock> list(Actor actor,PageResponse.Window page,Long warehouseId,Long variantId,String status) {
        var filter=new Queries(db).optional("i.variant_id=?",variantId);
        if(warehouseId!=null)filter.and("i.warehouse_id=?",warehouseId);else filter.and("w.is_default");
        if(!actor.manages())filter.and("v.active and p.active");
        String condition="case when on_hand=0 then 'ZERO' when on_hand<=minimum_stock then 'LOW' else 'OK' end";
        if(status!=null)filter.and(condition+"=?",status);
        return filter.page(page,"i.id,i.warehouse_id,i.variant_id,v.sku,p.name,v.label,i.on_hand,v.minimum_stock,i.version,"+
                condition+" status"+(actor.manages()?",i.avg_cost":""),"""
                from inventory i join product_variants v on v.id=i.variant_id join products p on p.id=v.product_id
                join warehouses w on w.id=i.warehouse_id
                ""","v.sku,i.id",(r,n)->new Stock(r.getLong("id"),r.getLong("warehouse_id"),r.getLong("variant_id"),
                r.getString("sku"),r.getString("name")+" "+r.getString("label"),r.getInt("on_hand"),
                r.getInt("minimum_stock"),r.getString("status"),actor.manages()?r.getString("avg_cost"):null,r.getLong("version")));
    }

    public PageResponse<Movement> movements(PageResponse.Window page,long id,String reason,LocalDate from,LocalDate to) {
        var filter=new Queries(db).and("m.inventory_id=?",id).optional("m.reason=?",reason);
        if(from!=null)filter.and("m.occurred_at>=?",from.atStartOfDay(clock.getZone()).toOffsetDateTime());
        if(to!=null)filter.and("m.occurred_at<?",to.plusDays(1).atStartOfDay(clock.getZone()).toOffsetDateTime());
        return filter.page(page,"m.*,u.name","from stock_movements m join users u on u.id=m.actor_id","m.id desc",
                (r,n)->new Movement(r.getLong("id"),r.getTimestamp("occurred_at").toInstant(),r.getString("name"),
                r.getString("reason"),r.getInt("delta"),r.getInt("balance_after"),r.getString("source_type"),
                r.getLong("source_line_id"),r.getString("unit_cost")));
    }
}
