package bd.edu.seu.stockflow.dispatch.application;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.domain.Money;
import bd.edu.seu.stockflow.platform.web.Rejection;
import jakarta.validation.constraints.*;
import java.sql.Timestamp;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class Destinations {
    public record Request(@Positive long addressId,@NotBlank String method,String manualFee) {}
    public record Quote(long quoteId,String fee,String method,long rateVersion,Instant expiresAt) {}
    private final JdbcTemplate db;
    private final Clock clock;
    public Destinations(JdbcTemplate db,Clock clock) {this.db=db;this.clock=clock;}

    @Transactional
    public Quote quote(Actor actor,Request request) {
        if(!actor.sells())throw Rejection.forbidden();
        if(request.method().equals("APPROVED")&&request.manualFee()==null) {
            return db.query("""
                select q.id,q.fee,q.method,q.rate_version,q.expires_at from delivery_quotes q
                join customer_addresses a on q.address_id=a.id where a.id=? and q.approved_by is not null
                and q.expires_at>? and (q.address_snapshot->>'version')::bigint=a.version order by q.id desc limit 1
                """,(r,i)->new Quote(r.getLong(1),r.getString(2),r.getString(3),r.getLong(4),r.getTimestamp(5).toInstant()),
                request.addressId(),Timestamp.from(clock.instant())).stream().findFirst().orElseThrow(
                    ()->new Rejection(422,"QUOTE_EXPIRED","Ask a manager to approve a fee for this address."));
        }
        if(!actor.manages())throw Rejection.forbidden();
        if(!"MANUAL".equals(request.method()))throw Rejection.invalid();
        var amount=Money.payable(request.manualFee());
        var expires=clock.instant().plusSeconds(900);
        var ids=db.queryForList("""
            insert into delivery_quotes(address_id,address_snapshot,method,fee,rate_version,expires_at,approved_by,created_by)
            select a.id,jsonb_build_object('address',a.address,'label',a.label,'area',a.area,'city',a.city,
                'landmark',a.landmark,'version',a.version,'latitude',a.latitude,'longitude',a.longitude,
                'name',c.name,'phone',c.phone),'MANUAL',?,1,?,?,?
            from customer_addresses a join customers c on c.id=a.customer_id where a.id=? and c.active returning id
            """,Long.class,amount,Timestamp.from(expires),actor.id(),actor.id(),request.addressId());
        if(ids.isEmpty())throw Rejection.missing();
        return new Quote(ids.getFirst(),amount.toPlainString(),"MANUAL",1,expires);
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public Long create(long actor,long sale,Long quote) {
        if(quote==null)return null;
        long id=db.queryForObject("""
            insert into deliveries(sale_id,quote_id,address_snapshot,latitude,longitude,state,created_by)
            select ?,q.id,q.address_snapshot,(q.address_snapshot->>'latitude')::numeric,
               (q.address_snapshot->>'longitude')::numeric,'PENDING',? from delivery_quotes q where id=? returning id
            """,Long.class,sale,actor,quote);
        db.update("insert into delivery_events(delivery_id,next_state,actor_id) values(?,'PENDING',?)",id,actor);
        return id;
    }
}
