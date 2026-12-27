package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.application.StaffService;
import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.inventory.domain.StockKey;
import bd.edu.seu.stockflow.sales.application.SalesService;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
    "logging.level.bd.edu.seu.stockflow.platform.web.RequestIds=WARN"})
class CheckoutBenchmark extends ShopFixture {
    @Autowired StaffService staff;
    @Autowired SalesService sales;
    @Autowired ObjectMapper json;
    @LocalServerPort int port;
    private final List<HttpClient> clients=new ArrayList<>();
    private final List<String> tokens=new ArrayList<>();
    private final List<Long> ids=new ArrayList<>();
    private final Set<Long> invoices=ConcurrentHashMap.newKeySet();

    private HttpRequest.Builder request(String path){
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/"+path)).timeout(Duration.ofSeconds(15));
    }
    private HttpRequest post(String path,String token,Object body) throws Exception{
        return request(path).header("Content-Type","application/json").header("X-CSRF-TOKEN",token)
            .header("Idempotency-Key",UUID.randomUUID().toString())
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
    }
    private JsonNode send(int index,HttpRequest request,int expected) throws Exception {
        var response=clients.get(index).send(request,HttpResponse.BodyHandlers.ofByteArray());
        if(response.statusCode()!=expected)throw new IllegalStateException("HTTP "+response.statusCode());
        return json.readTree(response.body());
    }
    private String csrf(int index)throws Exception{
        return send(index,request("csrf").GET().build(),200).get("token").asText();
    }
    private void login() throws Exception{
        String password=UUID.randomUUID().toString();
        staff.create(null,new StaffService.NewUser("bench","Bench",Set.of(Role.CASHIER),password));
        for(int i=0;i<10;i++){
            clients.add(HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL))
                .version(HttpClient.Version.HTTP_1_1).build());
            send(i,post("sessions",csrf(i),Map.of("login","bench","password",password)),200);
            tokens.add(csrf(i));
        }
    }
    private Cart cart(long id){
        return new Cart(null,null,List.of(new Item(id,1,null)),null,null,"CASH","230.00",null,null,null);
    }
    private void seed()throws Exception{
        var till=user(Role.CASHIER);
        var owner=user(Role.ADMIN);
        long warehouse=tx.execute(status->ledger.warehouse(null));
        ids.addAll(db.queryForList("""
           with c as (insert into categories(name) values('Load fixture') returning id),
           p as (insert into products(name,category_id) select 'Lamp',id from c returning id)
           insert into product_variants(product_id,sku,label,unit,purchase_cost,retail_price,wholesale_price)
           select p.id,'LOAD-'||n,'Model '||n,'pc',160,230,200 from p cross join generate_series(1,1000) n order by n
           returning id
           """,Long.class));
        assertThat(ids).hasSize(1000);
        for(long id:ids)open(new StockKey(warehouse,id),20,owner.id());
        db.execute("analyze product_variants");
        db.execute("analyze inventory");
        var plan=db.queryForList("explain select id from product_variants where active and sku='LOAD-55'",String.class);
        System.out.println("Benchmark SKU plan "+plan);
        assertThat(plan.toString()).contains("Index");
        exercise(0,0,false);
        try(var pool=Executors.newFixedThreadPool(4)){
            for(int batch=0;batch<10;batch++){
                List<Future<?>> tasks=new ArrayList<>();
                for(int t=0;t<4;t++){
                    int start=t*250;
                    tasks.add(pool.submit(()->{
                        for(int i=start;i<start+250;i++)sales.checkout(till,UUID.randomUUID(),cart(ids.get(i)));
                    }));
                }
                for(var task:tasks)task.get(180,TimeUnit.SECONDS);
                System.out.println("Seed committed "+(batch+1)*1000);
            }
        }
        assertThat(db.queryForObject("select count(*) from sales",Integer.class)).isEqualTo(10000);
        assertThat(db.queryForObject("select count(*) from product_variants",Integer.class)).isEqualTo(1000);
        System.out.println("Benchmark variants=1000 sales=10000 real checkouts clients=10 PDF worker off");
    }
    private void exercise(int client,int n,boolean checkout)throws Exception{
        int index=(n*73)%1000;
        long id=ids.get(index);
        if(checkout){
            var body=send(client,post("sales",tokens.get(client),cart(id)),201);
            if(!"230.00".equals(body.path("total").asText())||!invoices.add(body.get("invoiceId").asLong()))
                throw new IllegalStateException("Unexpected invoice");
        }else{
            var result=send(client,request("variants?sku=LOAD-"+(index+1)).GET().build(),200);
            if(result.path("totalElements").asInt()!=1||result.path("items").path(0).path("id").asLong()!=id)
                throw new IllegalStateException("Wrong SKU");
        }
    }
    private void measure(boolean checkout)throws Exception{
        var samples=new ConcurrentLinkedQueue<Long>();
        var errors=new ConcurrentLinkedQueue<String>();
        var barrier=new CyclicBarrier(10);
        try(var pool=Executors.newFixedThreadPool(10)){
            var tasks=new ArrayList<Future<?>>();
            for(int c=0;c<10;c++){
                int client=c;
                tasks.add(pool.submit(()->{
                    barrier.await(15,TimeUnit.SECONDS);
                    for(int i=0;i<20;i++){
                        long start=System.nanoTime();
                        try{exercise(client,client+10*i,checkout);samples.add(System.nanoTime()-start);}
                        catch(Exception e){errors.add(e instanceof IllegalStateException?e.getMessage():e.getClass().getSimpleName());}
                    }
                    return null;
                }));
            }
            for(var task:tasks)task.get(360,TimeUnit.SECONDS);
        }
        var sorted=samples.stream().sorted().mapToDouble(v->v/1_000_000.0).toArray();
        System.out.printf(Locale.ROOT,"Benchmark %s requests=200 clients=10 success=%d errors=%d %s%n",
            checkout?"checkout":"search",sorted.length,errors.size(),errors);
        assertThat(sorted).hasSize(200);
        System.out.printf(Locale.ROOT,"Benchmark %s p50=%.3f p95=%.3f max=%.3f milliseconds%n",
            checkout?"checkout":"search",sorted[99],sorted[189],sorted[199]);
        assertThat(sorted[189]).isLessThan(checkout?2000.0:500.0);
    }

    @Test void measuredHttp() throws Exception{
        try{
            login();seed();measure(false);measure(true);reconcile();
            assertThat(invoices).hasSize(200);
            for(String table:List.of("sales","invoices","payment_allocations"))
                assertThat(db.queryForObject("select count(*) from "+table,Integer.class)).isEqualTo(10200);
            assertThat(db.queryForObject("select sum(on_hand) from inventory",Integer.class)).isEqualTo(9800);
            System.out.println("Benchmark verified 10200 sales, invoices and allocations. Stock 9800, ledger matches.");
        }finally{clients.forEach(HttpClient::close);}
    }
}

