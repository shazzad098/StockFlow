package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.pdf.InvoiceRenderer;
import bd.edu.seu.stockflow.sales.application.SalesService;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.ByteArrayOutputStream;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="STOCKFLOW_TEST_PG_BIN",matches=".+")
class RestoreIT extends ShopFixture {
    @Autowired SalesService sales;
    @Autowired InvoiceRenderer renderer;
    @Autowired Intents intents;

    private Map<String,Object> summary(JdbcTemplate source){
        return source.queryForMap("""
            select (select version from flyway_schema_history where success order by installed_rank desc limit 1) migration,
              (select count(*) from sales) sales,(select count(*) from invoices) invoices,
              (select number from invoices order by id desc limit 1) last_invoice,
              (select count(*) from inventory) balances,(select sum(on_hand) from inventory) units,
              (select count(*) from stock_movements) movements,(select count(*) from payments) payments,
              (select sum(amount) from payment_allocations) allocated,(select sum(total) from sales) billed
            """);
    }

    @Test
    void coldBackupRestoredToIndependentCluster() throws Exception {
        var actor=user(Role.CASHIER);
        var key=sku();open(key,10,actor.id());
        var cart=new Cart(null,null,List.of(new Item(key.variantId(),2,null)),null,null,"CASH","460.00",null,null,null);
        var sale=sales.checkout(actor,UUID.randomUUID(),cart).body();
        var before=summary(db);
        var pool=db.getDataSource().unwrap(com.zaxxer.hikari.HikariDataSource.class);
        pool.getHikariPoolMXBean().softEvictConnections();
        try{
            restoreIsolatedCluster((url,login,password)->{
                var target=new DriverManagerDataSource(url,login,password);
                Flyway.configure().dataSource(target).load().validate();
                var copy=new JdbcTemplate(target);
                var after=summary(copy);
                System.out.println("Recovery source "+before);
                System.out.println("Recovery target "+after);
                assertThat(after).isEqualTo(before);
                for(String query:List.of(
                    "select i.id from inventory i left join stock_movements m on m.inventory_id=i.id group by i.id having i.on_hand<>coalesce(sum(m.delta),0)",
                    "select s.id from sales s left join invoices n on n.sale_id=s.id group by s.id having count(n.id)<>1",
                    "select s.id from sales s left join sale_items l on l.sale_id=s.id group by s.id having count(l.id)=0 or s.total<>sum(l.net_amount+l.vat)+s.delivery_fee")){
                    var rows=copy.queryForList(query);
                    System.out.println("Recovery exceptions="+rows.size()+" SQL "+query);
                    assertThat(rows).isEmpty();
                }
                var json=copy.queryForObject("select snapshot_json from invoices where id=?",String.class,sale.invoiceId());
                var bytes=new ByteArrayOutputStream();
                renderer.render(intents.read(json,SalesService.Snapshot.class),bytes);
                var pdf=new PdfReader(bytes.toByteArray());
                try{
                    assertThat(new PdfTextExtractor(pdf).getTextFromPage(1)).contains(sale.invoiceNumber(),"460.00");
                }finally{pdf.close();}
                System.out.println("Recovery Flyway validated and reopened invoice "+sale.invoiceNumber()+" BDT 460.00");
            });
        }finally{pool.getHikariPoolMXBean().softEvictConnections();}
    }
}
