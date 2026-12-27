package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.*;
import bd.edu.seu.stockflow.inventory.application.Ledger;
import bd.edu.seu.stockflow.inventory.domain.StockKey;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

abstract class ShopFixture extends PostgresITSupport {
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate tx;
    @Autowired Ledger ledger;
    Actor user(Role role) {
        String login=UUID.randomUUID().toString();
        long id=db.queryForObject("insert into users(login_normalized,name,password_hash) values(?,'Demo','disabled') returning id",
                Long.class,login);
        db.update("insert into user_roles(user_id,role_id) select ?,id from roles where code=?",id,role.name());
        return new Actor(id,login,"Demo",null,Set.of(role),0,0);
    }
    StockKey sku() {
        String unique=UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        long variant=db.queryForObject("""
                with cat as (insert into categories(name) values(?) returning id),
                p as (insert into products(name,category_id) select 'Test bulb',id from cat returning id)
                insert into product_variants(product_id,sku,label,unit,purchase_cost,retail_price,wholesale_price)
                select id,?,'18 W','pc',160,230,200 from p returning id
                """,Long.class,unique,unique);
        return new StockKey(db.queryForObject("select id from warehouses where is_default",Long.class),variant);
    }
    void open(StockKey sku,int qty,long actor) {
        tx.executeWithoutResult(s->ledger.opening(ledger.lock(List.of(sku)).get(sku),qty,new BigDecimal("160"),actor));
    }
    int stock(StockKey key) {
        return db.queryForObject("select on_hand from inventory where warehouse_id=? and variant_id=?",Integer.class,
                key.warehouseId(),key.variantId());
    }
    void reconcile() {
        org.assertj.core.api.Assertions.assertThat(db.queryForList("""
            select i.id from inventory i left join stock_movements m on i.id=m.inventory_id
            group by i.id having i.on_hand<>coalesce(sum(m.delta),0)
            """)).isEmpty();
    }
}
