package bd.edu.seu.stockflow.platform.demo;

import bd.edu.seu.stockflow.inventory.application.Ledger;
import bd.edu.seu.stockflow.inventory.domain.StockKey;
import java.math.BigDecimal;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("demo & classroom")
public class Classroom {
    private final JdbcTemplate db;
    private final Ledger ledger;

    public Classroom(JdbcTemplate db,Ledger ledger){this.db=db;this.ledger=ledger;}

    @Transactional
    public void seed(long actor){
        if(db.queryForObject("select exists(select 1 from products union all select 1 from sales)",Boolean.class))
            throw new IllegalStateException("Use a new classroom database");
        long product=db.queryForObject("""
            with c as (insert into categories(name) values('Lighting') returning id)
            insert into products(name,category_id) select 'Osaka Eco LED Bulb',id from c returning id
            """,Long.class);
        long supplier=db.queryForObject("""
            insert into suppliers(company,contact,phone,lead_days)
            values('Demo Lighting Supply','Shop desk','TEST',3) returning id
            """,Long.class);
        add(product,supplier,actor,5,55,90,80,50);
        add(product,supplier,actor,12,95,150,135,40);
        add(product,supplier,actor,18,160,230,210,10);
        db.update("""
            with c as (insert into customers(name,type,credit_limit) values('Demo North','RETAIL',1000) returning id)
            insert into customer_addresses(customer_id,label,address,area,city,latitude,longitude,is_default)
            select id,'Shop','Example Lane 7','North','Demo City',23.81,90.41,true from c
            """);
        db.update("update settings set value_json=jsonb_build_object('percent','5.00'),version=version+1 where key='vat'");
    }

    private void add(long product,long supplier,long actor,int watts,int cost,int price,int wholesale,int qty){
        long variant=db.queryForObject("""
            insert into product_variants(product_id,sku,label,unit,purchase_cost,retail_price,wholesale_price,minimum_stock)
            values(?,?,?,'pc',?,?,?,5) returning id
            """,Long.class,product,"OSA-%03d".formatted(watts),watts+" W",cost,price,wholesale);
        db.update("insert into supplier_variants(supplier_id,variant_id) values(?,?)",supplier,variant);
        var key=new StockKey(ledger.warehouse(null),variant);
        ledger.opening(ledger.lock(java.util.List.of(key)).get(key),qty,BigDecimal.valueOf(cost),actor);
    }
}
