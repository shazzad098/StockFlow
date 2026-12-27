package bd.edu.seu.stockflow.catalog.application;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.domain.Money;
import bd.edu.seu.stockflow.platform.web.*;
import bd.edu.seu.stockflow.platform.web.PageResponse.Window;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.sql.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Catalog {
    public record VariantInput(@NotBlank String sku,String barcode,@NotBlank String label,@NotBlank String unit,
           @NotNull String purchaseCost,@NotNull String retailPrice,@NotNull String wholesalePrice,
           @Min(0) int minimumStock,@Min(0) int safetyStock) {}
    public record Create(@NotBlank String name,@Positive long categoryId,@Positive Long brandId,
                         String description,@NotEmpty List<@NotNull @Valid VariantInput> variants) {}
    public record Edit(@NotNull Long version,String name,@Positive Long categoryId,@Positive Long brandId,
                       String description,Boolean active) {}
    public record Price(@NotNull Long version,String purchaseCost,String retailPrice,String wholesalePrice,
                        @Min(0) Integer minimumStock,@Min(0) Integer safetyStock,Boolean active,@NotBlank String reason) {}
    public record Named(long id,String name,boolean active,long version) {}
    public record Name(@NotBlank String name) {}
    public record ChangeName(@NotNull Long version,String name,Boolean active) {}
    public record Product(long id,String name,long categoryId,Long brandId,String description,boolean active,long version,
                          String imageUrl,List<Variant> variants) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Variant(long id,long productId,String productName,String sku,String barcode,String label,String unit,
                          String purchaseCost,String retailPrice,String wholesalePrice,int minimumStock,int safetyStock,
                          boolean active,long version,int available) {}
    private static final String JOIN="""
        from product_variants v join products p on p.id=v.product_id join inventory i on i.variant_id=v.id
        join warehouses w on w.id=i.warehouse_id
        """;
    private final JdbcTemplate db;
    public Catalog(JdbcTemplate db) { this.db=db; }

    private static String code(String code) { return code.strip().toUpperCase(Locale.ROOT); }
    private static String table(String type) {
        return switch(type) {
            case "categories" -> "categories";
            case "brands" -> "brands";
            default -> throw Rejection.missing();
        };
    }
    private static Named named(ResultSet rs,int row) throws SQLException {
        return new Named(rs.getLong("id"),rs.getString("name"),rs.getBoolean("active"),rs.getLong("version"));
    }

    public PageResponse<Named> names(String type,Window page) {
        return new Queries(db).page(page,"*","from "+table(type),"normalized_name,id",Catalog::named);
    }

    @Transactional
    public Named saveName(Actor actor,String type,Long id,ChangeName body) {
        String table=table(type);
        if (id==null) return db.queryForObject("insert into "+table+" (name,created_by) values(?,?) returning *",
                Catalog::named,body.name().strip(),actor.id());
        checkVersion(table,id,body.version());
        return db.queryForObject("update "+table+" set name=coalesce(?,name),active=coalesce(?,active),"+
                "version=version+1,updated_at=now() where id=? returning *",Catalog::named,body.name(),body.active(),id);
    }

    public void checkVersion(String table,long id,long version) {
        if (!Set.of("products","product_variants","categories","brands").contains(table)) throw Rejection.invalid();
        var stored=db.queryForList("select version from "+table+" where id=? for update",Long.class,id);
        if (stored.isEmpty()) throw Rejection.missing();
        if (stored.getFirst()!=version) throw Rejection.stale(stored.getFirst());
    }

    private static String columns(Actor actor) {
        return "v.id,v.product_id,p.name product_name,v.sku,v.barcode,v.label,v.unit,v.retail_price,"+
               "v.wholesale_price,v.minimum_stock,v.safety_stock,v.active,v.version,i.on_hand"+
               (actor.manages()?",v.purchase_cost":",null as purchase_cost");
    }

    private static Variant variant(ResultSet rs,int row) throws SQLException {
        return new Variant(rs.getLong("id"),rs.getLong("product_id"),rs.getString("product_name"),
            rs.getString("sku"),rs.getString("barcode"),rs.getString("label"),rs.getString("unit"),
            rs.getString("purchase_cost"),rs.getString("retail_price"),rs.getString("wholesale_price"),
            rs.getInt("minimum_stock"),rs.getInt("safety_stock"),rs.getBoolean("active"),
            rs.getLong("version"),rs.getInt("on_hand"));
    }

    private Variant getVariant(Actor actor,long id) {
        return db.queryForObject("select "+columns(actor)+" "+JOIN+" where w.is_default and v.id=?",Catalog::variant,id);
    }

    public PageResponse<Variant> variants(Actor actor,Window page,String q,String sku,String barcode,Long warehouseId,
                                          boolean availableOnly,Long categoryId,Long brandId) {
        var filters=new Queries(db).and("p.active and v.active").optional("p.category_id=?",categoryId)
            .optional("p.brand_id=?",brandId);
        if (warehouseId==null) filters.and("w.is_default"); else filters.and("i.warehouse_id=?",warehouseId);
        if (sku!=null) filters.and("v.sku=?",code(sku));
        if (barcode!=null) filters.and("v.barcode=?",code(barcode));
        if (availableOnly) filters.and("i.on_hand>0");
        if (q!=null && !q.isBlank())
            filters.and("position(? in v.sku)>0 or position(lower(?) in lower(p.name||' '||v.label))>0 or v.barcode=?",
                        code(q),q.strip(),code(q));
        return filters.page(page,columns(actor),JOIN,"v.sku,v.id",Catalog::variant);
    }

    private Product product(Actor actor,ResultSet row) throws SQLException {
        long id=row.getLong("id");
        var variants=db.query("select "+columns(actor)+" "+JOIN+" where w.is_default and p.id=?"+
                (actor.manages()?"":" and v.active")+" order by v.id",Catalog::variant,id);
        return new Product(id,row.getString("name"),row.getLong("category_id"),row.getObject("brand_id",Long.class),
                row.getString("description"),row.getBoolean("active"),row.getLong("version"),
                row.getString("image_key")==null?null:"/api/v1/products/"+id+"/image",variants);
    }

    public Product product(Actor actor,long id) {
        return db.query("select * from products where id=?"+(actor.manages()?"":" and active"),
                (rs,i)->product(actor,rs),id).stream().findFirst().orElseThrow(Rejection::missing);
    }

    public PageResponse<Product> products(Actor actor,Window page,String q,Long categoryId,Long brandId,boolean active) {
        if (!active&&!actor.manages()) throw Rejection.forbidden();
        var filters=new Queries(db).and("p.active=?",active)
                .optional("p.category_id=?",categoryId).optional("p.brand_id=?",brandId);
        if (q!=null&&!q.isBlank()) filters.and("""
            position(lower(?) in lower(p.name))>0 or exists (select 1 from product_variants v where
            v.product_id=p.id and (v.active or ?) and (position(? in v.sku)>0 or v.barcode=?))
            """,q.strip(),actor.manages(),code(q),code(q));
        return filters.page(page,"p.*","from products p","p.name,p.id",(rs,i)->product(actor,rs));
    }

    private void activeName(String type,Long id) {
        if (id!=null && db.queryForList("select id from "+table(type)+" where id=? and active for share",id).isEmpty())
            throw Rejection.invalid();
    }

    @Transactional
    public Product create(Actor actor,Create body) {
        activeName("categories",body.categoryId());
        activeName("brands",body.brandId());
        long id=db.queryForObject("""
            insert into products(name,category_id,brand_id,description,created_by) values(?,?,?,?,?) returning id
            """,Long.class,body.name().strip(),body.categoryId(),body.brandId(),body.description(),actor.id());
        for (var item:body.variants()) insertVariant(actor,id,item);
        return product(actor,id);
    }

    @Transactional
    public Variant add(Actor actor,long productId,VariantInput input) {
        if (db.queryForList("select id from products where id=? and active for update",productId).isEmpty())
            throw Rejection.missing();
        return getVariant(actor,insertVariant(actor,productId,input));
    }

    private long insertVariant(Actor actor,long id,VariantInput input) {
        try {
            return db.queryForObject("""
                insert into product_variants(product_id,sku,barcode,label,unit,purchase_cost,retail_price,
                    wholesale_price,minimum_stock,safety_stock,created_by) values(?,?,?,?,?,?,?,?,?,?,?) returning id
                """,Long.class,id,code(input.sku()),input.barcode()==null||input.barcode().isBlank()?null:code(input.barcode()),
                input.label().strip(),input.unit().strip(),Money.cost(input.purchaseCost()),Money.payable(input.retailPrice()),
                Money.payable(input.wholesalePrice()),input.minimumStock(),input.safetyStock(),actor.id());
        } catch (DuplicateKeyException e) {
            throw new Rejection(409,"DUPLICATE_CODE","SKU or barcode already exists.",Map.of("sku",code(input.sku())));
        }
    }

    @Transactional
    public Product edit(Actor actor,long id,Edit body) {
        activeName("categories",body.categoryId());
        activeName("brands",body.brandId());
        checkVersion("products",id,body.version());
        db.update("""
            update products set name=coalesce(?,name),category_id=coalesce(?,category_id),brand_id=coalesce(?,brand_id),
            description=coalesce(?,description),active=coalesce(?,active),updated_at=now(),version=version+1 where id=?
            """,body.name(),body.categoryId(),body.brandId(),body.description(),body.active(),id);
        return product(actor,id);
    }

    @Transactional
    public Variant price(Actor actor,long id,Price body) {
        checkVersion("product_variants",id,body.version());
        db.update("""
            update product_variants set purchase_cost=coalesce(?,purchase_cost),retail_price=coalesce(?,retail_price),
            wholesale_price=coalesce(?,wholesale_price),minimum_stock=coalesce(?,minimum_stock),
            safety_stock=coalesce(?,safety_stock),active=coalesce(?,active),updated_at=now(),version=version+1 where id=?
            """,body.purchaseCost()==null?null:Money.cost(body.purchaseCost()),
            body.retailPrice()==null?null:Money.payable(body.retailPrice()),
            body.wholesalePrice()==null?null:Money.payable(body.wholesalePrice()),
            body.minimumStock(),body.safetyStock(),body.active(),id);
        return getVariant(actor,id);
    }
}

