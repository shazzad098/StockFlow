package bd.edu.seu.stockflow.partners.application;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.domain.Money;
import bd.edu.seu.stockflow.platform.web.*;
import bd.edu.seu.stockflow.platform.web.PageResponse.Window;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Directory {
    public enum Type {RETAIL,WHOLESALE,CORPORATE}
    public record Address(Long id,String label,@NotBlank String address,@NotBlank String area,
                 @NotBlank String city,String landmark,BigDecimal latitude,BigDecimal longitude,boolean isDefault) {}
    public record CustomerInput(Long version,String name,String phone,@Email String email,Type type,
                                String creditLimit,Boolean active,List<@NotNull @Valid Address> addresses) {}
    public record SupplierInput(Long version,String company,String contact,String phone,@Email String email,
                 @Min(0) Integer leadDays,List<@Positive @NotNull Long> variantIds,Boolean active,
                 List<@NotNull @Valid Address> addresses) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Customer(long id,long version,String name,String phone,String email,Type type,String creditLimit,
                           boolean active,List<Address> addresses) {}
    public record Supplier(long id,long version,String company,String contact,String phone,String email,int leadDays,
                           List<Long> variantIds,boolean active,List<Address> addresses) {}
    private final JdbcTemplate db;
    public Directory(JdbcTemplate db) {this.db=db;}

    private enum Partner {
        CUSTOMER("customer"),SUPPLIER("supplier");
        final String name;
        Partner(String name) {this.name=name;}
    }

    private void lock(Partner partner,long id,Long expected) {
        if(expected==null)throw Rejection.invalid();
        var versions=db.queryForList("select version from "+partner.name+"s where id=? for update",Long.class,id);
        if(versions.isEmpty())throw Rejection.missing();
        if(!versions.getFirst().equals(expected))throw Rejection.stale(versions.getFirst());
    }

    private List<Address> addresses(Partner kind,long id) {
        return db.query("select * from "+kind.name+"_addresses where "+kind.name+"_id=? order by is_default desc,id",
            (r,n)->new Address(r.getLong("id"),r.getString("label"),r.getString("address"),r.getString("area"),
                    r.getString("city"),r.getString("landmark"),r.getBigDecimal("latitude"),
                    r.getBigDecimal("longitude"),r.getBoolean("is_default")),id);
    }

    public static void validatePin(BigDecimal lat,BigDecimal lng) {
        if ((lat==null)!=(lng==null) || lat!=null && (lat.abs().compareTo(BigDecimal.valueOf(90))>0
                || lng.abs().compareTo(BigDecimal.valueOf(180))>0)) throw Rejection.invalid();
    }

    private long saveAddress(Actor actor,Partner kind,long owner,Address a) {
        validatePin(a.latitude(),a.longitude());
        String table=kind.name+"_addresses";
        String fk=kind.name+"_id";
        String label=a.label()==null||a.label().isBlank()?"Main":a.label();
        if(a.isDefault()) db.update("update "+table+" set is_default=false,version=version+1,updated_at=now() where "+fk+"=? and is_default",owner);
        if(a.id()!=null) {
            int changed=db.update("update "+table+" set label=?,address=?,area=?,city=?,landmark=?,latitude=?,longitude=?,"+
                    "is_default=?,version=version+1,updated_at=now() where id=? and "+fk+"=?",
                    label,a.address(),a.area(),a.city(),a.landmark(),a.latitude(),a.longitude(),a.isDefault(),a.id(),owner);
            if(changed==0)throw Rejection.missing();
            return a.id();
        }
        return db.queryForObject("insert into "+table+"("+fk+",label,address,area,city,landmark,latitude,longitude,is_default,created_by) "+
                "values(?,?,?,?,?,?,?,?,?,?) returning id",Long.class,owner,label,a.address(),a.area(),a.city(),a.landmark(),
                a.latitude(),a.longitude(),a.isDefault(),actor.id());
    }

    private void saveAddresses(Actor actor,Partner kind,long owner,List<Address> addresses) {
        if(addresses==null)return;
        if(addresses.stream().filter(Address::isDefault).count()>1) throw Rejection.invalid();
        for(var address:addresses) saveAddress(actor,kind,owner,address);
    }

    @Transactional
    public long add(Actor actor,long customer,Address address) {
        if(address.id()!=null)throw Rejection.invalid();
        if(db.update("update customers set version=version+1,updated_at=now() where id=? and active",customer)==0)
            throw Rejection.missing();
        return saveAddress(actor,Partner.CUSTOMER,customer,address);
    }

    public record Pin(@NotNull Long version,@Positive long addressId,BigDecimal latitude,BigDecimal longitude) {}

    @Transactional
    public Customer pin(Actor actor,long id,Pin pin) {
        if(!actor.sells())throw Rejection.forbidden();
        validatePin(pin.latitude(),pin.longitude());
        lock(Partner.CUSTOMER,id,pin.version());
        if(db.update("""
            update customer_addresses set latitude=?,longitude=?,version=version+1,updated_at=now()
            where id=? and customer_id=?
            """,pin.latitude(),pin.longitude(),pin.addressId(),id)!=1)throw Rejection.missing();
        if(db.update("update customers set version=version+1,updated_at=now() where id=? and active",id)!=1)
            throw Rejection.missing();
        return db.queryForObject("select "+customerColumns(actor)+" from customers where id=?",(r,n)->customer(actor,r),id);
    }

    private Customer customer(Actor actor,ResultSet r) throws SQLException {
        long id=r.getLong("id");
        return new Customer(id,r.getLong("version"),r.getString("name"),r.getString("phone"),r.getString("email"),
                Type.valueOf(r.getString("type")),actor.manages()?r.getString("credit_limit"):null,r.getBoolean("active"),
                addresses(Partner.CUSTOMER,id));
    }

    private static String customerColumns(Actor actor) {
        return "id,name,phone,email,type,version,active"+(actor.manages()?",credit_limit":"");
    }

    public PageResponse<Customer> customers(Actor actor,Window page,String q,Type type) {
        var query=new Queries(db);
        if(!actor.manages()) query.and("active");
        if(type!=null)query.and("type=?",type.name());
        if(q!=null)query.and("position(lower(?) in lower(name||' '||coalesce(phone,'')))>0",q);
        return query.page(page,customerColumns(actor),"from customers","name,id",(r,n)->customer(actor,r));
    }

    @Transactional
    public Customer customer(Actor actor,Long id,CustomerInput body) {
        if(!actor.manages() && (body.creditLimit()!=null || body.active()!=null))throw Rejection.forbidden();
        var limit=body.creditLimit()==null?null:Money.payable(body.creditLimit());
        if(id==null) {
            if(body.type()==null||body.name()==null||body.name().isBlank())throw Rejection.invalid();
            id=db.queryForObject("""
                insert into customers(name,phone,email,type,credit_limit,created_by) values(?,?,?,?,coalesce(?,0),?) returning id
                """,Long.class,body.name(),body.phone(),body.email(),body.type().name(),limit,actor.id());
        } else {
            lock(Partner.CUSTOMER,id,body.version());
            if(db.update("""
                update customers set name=coalesce(?,name),phone=coalesce(?,phone),email=coalesce(?,email),
                   type=coalesce(?,type),credit_limit=coalesce(?,credit_limit),active=coalesce(?,active),
                   version=version+1,updated_at=now() where id=? and (active or ?)
                """,body.name(),body.phone(),body.email(),body.type()==null?null:body.type().name(),
                    limit,body.active(),id,actor.manages())==0)throw Rejection.missing();
        }
        saveAddresses(actor,Partner.CUSTOMER,id,body.addresses());
        return db.queryForObject("select "+customerColumns(actor)+" from customers where id=?",(r,n)->customer(actor,r),id);
    }

    private Supplier supplier(ResultSet row,int index) throws SQLException {
        long id=row.getLong("id");
        return new Supplier(id,row.getLong("version"),row.getString("company"),row.getString("contact"),
            row.getString("phone"),row.getString("email"),row.getInt("lead_days"),
            db.queryForList("select variant_id from supplier_variants where supplier_id=? order by variant_id",Long.class,id),
            row.getBoolean("active"),addresses(Partner.SUPPLIER,id));
    }

    public PageResponse<Supplier> suppliers(Window page,String q,Long variantId) {
        var query=new Queries(db);
        if(q!=null)query.and("position(lower(?) in lower(company||' '||phone||' '||contact))>0",q);
        query.optional("exists(select 1 from supplier_variants sv where sv.supplier_id=s.id and sv.variant_id=?)",variantId);
        return query.page(page,"s.*","from suppliers s","company,id",this::supplier);
    }

    @Transactional
    public Supplier supplier(Actor actor,Long id,SupplierInput input) {
        if(id==null) {
            if(input.company()==null||input.contact()==null||input.phone()==null||input.leadDays()==null)
                throw Rejection.invalid();
            id=db.queryForObject("""
                insert into suppliers(company,contact,phone,email,lead_days,created_by) values(?,?,?,?,?,?) returning id
                """,Long.class,input.company(),input.contact(),input.phone(),input.email(),input.leadDays(),actor.id());
        } else {
            lock(Partner.SUPPLIER,id,input.version());
            db.update("""
                update suppliers set company=coalesce(?,company),contact=coalesce(?,contact),phone=coalesce(?,phone),
                    email=coalesce(?,email),lead_days=coalesce(?,lead_days),active=coalesce(?,active),
                    version=version+1,updated_at=now() where id=?
                """,input.company(),input.contact(),input.phone(),input.email(),input.leadDays(),input.active(),id);
        }
        if(input.variantIds()!=null) {
            var ids=new TreeSet<>(input.variantIds());
            for(long old:db.queryForList("select variant_id from supplier_variants where supplier_id=?",Long.class,id))
                if(!ids.contains(old))db.update("delete from supplier_variants where supplier_id=? and variant_id=?",id,old);
            for(long variant:ids)db.update("""
                insert into supplier_variants(supplier_id,variant_id,created_by) values(?,?,?) on conflict do nothing
                """,id,variant,actor.id());
        }
        saveAddresses(actor,Partner.SUPPLIER,id,input.addresses());
        return db.queryForObject("select * from suppliers where id=?",this::supplier,id);
    }
}
