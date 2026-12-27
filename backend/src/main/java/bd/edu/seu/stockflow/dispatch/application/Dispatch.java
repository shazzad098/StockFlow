package bd.edu.seu.stockflow.dispatch.application;

import bd.edu.seu.stockflow.identity.domain.*;
import bd.edu.seu.stockflow.platform.application.*;
import bd.edu.seu.stockflow.platform.web.*;
import bd.edu.seu.stockflow.platform.web.PageResponse.Window;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Dispatch {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Stop(long id,long version,String state,Long driverId,String name,String phone,String address,
                       String area,String city,String landmark,BigDecimal latitude,BigDecimal longitude) {}
    public record Driver(long id,String name) {}
    public record Change(@NotNull Long version,@NotBlank String state,Long driverId,String reason) {}
    public record Event(long id,String state,long version,Instant occurredAt) {}

    private static final String COLUMNS="""
        d.id,d.version,d.state,d.driver_id,d.latitude,d.longitude,
        d.address_snapshot->>'name' name,d.address_snapshot->>'phone' phone,
        d.address_snapshot->>'address' address,d.address_snapshot->>'area' area,
        d.address_snapshot->>'city' city,d.address_snapshot->>'landmark' landmark
        """;
    private static final String FROM=" from deliveries d join sales s on d.sale_id=s.id";
    private static final String DRIVERS="""
        select u.id,u.name from users u join user_roles ur on ur.user_id=u.id join roles r on ur.role_id=r.id
        where r.code='DRIVER' and u.enabled
        """;
    private final JdbcTemplate db;
    private final Clock clock;
    private final Intents intents;
    private final Events events;

    public Dispatch(JdbcTemplate db,Clock clock,Intents intents,Events events){
        this.db=db;this.clock=clock;this.intents=intents;this.events=events;
    }
    public List<Driver> drivers(Actor actor){
        if(!actor.manages())throw Rejection.forbidden();
        return db.query(DRIVERS+" order by u.name,u.id",(r,n)->new Driver(r.getLong(1),r.getString(2)));
    }
    private Stop stop(ResultSet r,int n)throws SQLException{
        return new Stop(r.getLong("id"),r.getLong("version"),r.getString("state"),r.getObject("driver_id",Long.class),
            r.getString("name"),r.getString("phone"),r.getString("address"),r.getString("area"),
            r.getString("city"),r.getString("landmark"),r.getBigDecimal("latitude"),r.getBigDecimal("longitude"));
    }

    private String scope(Actor actor) {
        if(actor.manages())return "true";
        if(actor.sells())return "s.cashier_id=?";
        if(actor.roles().contains(Role.DRIVER))return "d.driver_id=? and d.state in ('ASSIGNED','OUT_FOR_DELIVERY')";
        throw Rejection.forbidden();
    }

    private Stop get(Actor actor,long id,boolean lock){
        return db.query("select "+COLUMNS+FROM+" where d.id=? and "+scope(actor)+(lock?" for update of d":""),
            this::stop,actor.manages()?new Object[]{id}:new Object[]{id,actor.id()}).stream().findFirst()
            .orElseThrow(Rejection::missing);
    }
    public Stop get(Actor actor,long id){return get(actor,id,false);}

    public record Filters(String state,Long driverId,LocalDate date,String district,String bbox) {}

    private void bounds(Queries query,String bbox){
        if(bbox==null)return;
        try {
            var numbers=Arrays.stream(bbox.split(",",-1)).map(BigDecimal::new).toList();
            if(numbers.size()!=4||numbers.get(0).compareTo(numbers.get(2))>0||numbers.get(1).compareTo(numbers.get(3))>0)
                throw Window.invalidFilter();
            DirectoryBounds.validate(numbers);
            query.and("d.longitude between ? and ? and d.latitude between ? and ?",
                numbers.get(0),numbers.get(2),numbers.get(1),numbers.get(3));
        }catch(NumberFormatException e){throw Window.invalidFilter();}
    }
    private static class DirectoryBounds {
        static void validate(List<BigDecimal> numbers){
            for(int i=0;i<4;i++)
                if(numbers.get(i).abs().compareTo(BigDecimal.valueOf(i%2==0?180:90))>0)throw Window.invalidFilter();
        }
    }
    public PageResponse<Stop> list(Actor actor,Window page,Filters filters,String layer){
        var query=new Queries(db);
        bounds(query,filters.bbox());
        if(layer!=null)query.and("d.latitude is not null and d.longitude is not null");
        if(layer!=null&&!layer.equals("deliveries")){
            boolean buyers=layer.equals("customers");
            if(!buyers&&!layer.equals("suppliers"))throw Rejection.missing();
            if(buyers?!actor.sells():!actor.manages())throw Rejection.forbidden();
            String from=buyers?" from customer_addresses d join customers p on d.customer_id=p.id":
                " from supplier_addresses d join suppliers p on d.supplier_id=p.id";
            return query.and("p.active").page(page,"d.id,d.version,'LOCATION' state,null::bigint driver_id,d.latitude,d.longitude,"+
                (buyers?"p.name":"p.company")+" name,p.phone,d.address,d.area,d.city,d.landmark",from,"d.id",this::stop);
        }
        if(!actor.manages())query.and(scope(actor),actor.id());
        query.optional("d.state=?",filters.state()).optional("d.driver_id=?",filters.driverId())
                .optional("lower(d.address_snapshot->>'area')=lower(?)",filters.district());
        if(filters.date()!=null)query.and("d.created_at>=? and d.created_at<?",
            filters.date().atStartOfDay(clock.getZone()).toOffsetDateTime(),
            filters.date().plusDays(1).atStartOfDay(clock.getZone()).toOffsetDateTime());
        return query.page(page,COLUMNS,FROM,"d.id desc",this::stop);
    }

    @Transactional(rollbackFor=Exception.class)
    public Intents.Result<Event> change(Actor actor,long id,UUID key,Change body) {
        if(!actor.manages()&&!actor.roles().contains(Role.DRIVER))throw Rejection.forbidden();
        return intents.execute(actor.id(),"DELIVERY/"+id,key,body,Event.class,200,Event::id,
                ignored->get(actor,id),()->transition(actor,id,body));
    }

    private Event transition(Actor actor,long id,Change body){
        Stop current=get(actor,id,true);
        if(body.version()!=current.version())throw Rejection.stale(current.version());
        String next=body.state();
        Long driver=current.driverId();
        if(actor.manages()){
            if("ASSIGNED".equals(next)&&"PENDING".equals(current.state())){
                driver=body.driverId();
                if(driver==null||db.queryForList(DRIVERS+" and u.id=? for share of u",driver).isEmpty())
                    throw Rejection.invalid();
            } else if("PENDING".equals(next)&&"FAILED".equals(current.state())&&body.driverId()==null){
                driver=null;
            } else throw invalid();
        } else {
            if(!Objects.equals(driver,actor.id())||body.driverId()!=null)throw Rejection.forbidden();
            boolean pickup="ASSIGNED".equals(current.state())&&"OUT_FOR_DELIVERY".equals(next);
            boolean close="OUT_FOR_DELIVERY".equals(current.state())&&Set.of("FAILED","DELIVERED").contains(next);
            if(!pickup&&!close)throw invalid();
            if("FAILED".equals(next)&&(body.reason()==null||body.reason().isBlank()))throw Rejection.invalid();
        }
        if(body.reason()!=null&&body.reason().length()>500)throw Rejection.invalid();
        db.update("update deliveries set state=?,driver_id=?,version=version+1,updated_at=now() where id=?",next,driver,id);
        var time=clock.instant();
        db.update("""
            insert into delivery_events(delivery_id,previous_state,next_state,actor_id,occurred_at,reason)
            values(?,?,?,?,?,?)
            """,id,current.state(),next,actor.id(),Timestamp.from(time),body.reason());
        events.audit(actor.id(),"DELIVERY_"+next,"DELIVERY",id);
        return new Event(id,next,current.version()+1,time);
    }
    private Rejection invalid(){return new Rejection(409,"INVALID_TRANSITION","Delivery state changed. Refresh this stop.");}
}

