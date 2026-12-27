package bd.edu.seu.stockflow.platform.pdf;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.web.Rejection;
import bd.edu.seu.stockflow.sales.application.SalesService.Snapshot;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class InvoiceJobs {
    private record Job(long invoice,String owner,int attempts) {}
    public record Queued(long id,String pdfStatus) {}
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final Intents intents;
    private final InvoiceRenderer renderer;
    private final Path root;

    public InvoiceJobs(JdbcTemplate db,TransactionTemplate tx,Intents intents,InvoiceRenderer renderer,
                       @Value("${stockflow.storage}") String root){
        this.db=db;this.tx=tx;this.intents=intents;this.renderer=renderer;
        this.root=Path.of(root).toAbsolutePath().resolve("invoices");
    }

    private Job acquire(Long invoice) {
        return tx.execute(status->db.query("""
            with candidate as (
                select id from outbox_events where type='INVOICE_PDF' and aggregate_id=coalesce(?,aggregate_id)
                and ((state='PENDING' and next_attempt_at<=now()) or (state='PROCESSING' and lease_until<now()))
                order by next_attempt_at,id for update skip locked limit 1
            )
            update outbox_events set state='PROCESSING',lease_owner=?,lease_until=now()+interval '2 minutes',
            attempts=attempts+1 from candidate where outbox_events.id=candidate.id
            returning aggregate_id,lease_owner,attempts
            """,(r,n)->new Job(r.getLong(1),r.getString(2),r.getInt(3)),invoice,UUID.randomUUID().toString())
                .stream().findFirst().orElse(null));
    }

    public boolean process(Long target) {
        var job=acquire(target);
        if(job==null)return false;
        String name=job.invoice()+".pdf";
        Path temp=root.resolve(job.owner()+".tmp");
        try {
            var snapshot=intents.read(db.queryForObject("select snapshot_json from invoices where id=?",
                    String.class,job.invoice()),Snapshot.class);
            Files.createDirectories(root);
            try(var out=Files.newOutputStream(temp,StandardOpenOption.CREATE_NEW)){renderer.render(snapshot,out);}
            Files.move(temp,root.resolve(name),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } catch(IOException|RuntimeException failure) {
            try{Files.deleteIfExists(temp);}catch(IOException ignored){}
            finish(job,null);
            return true;
        }
        finish(job,name);
        return true;
    }

    private void finish(Job job,String key) {
        tx.executeWithoutResult(status->{
            String state=key!=null?"SENT":job.attempts()>=5?"DEAD":"PENDING";
            int updated=db.update("""
                update outbox_events set state=?,lease_until=null,lease_owner=null,last_error_code=?,
                next_attempt_at=now()+make_interval(secs=>?) where type='INVOICE_PDF' and aggregate_id=? and lease_owner=?
                """,state,key==null?"PDF_FAILED":null,1<<Math.min(8,job.attempts()),job.invoice(),job.owner());
            if(updated==1)db.update("update invoices set pdf_key=?,pdf_status=? where id=?",key,
                    key!=null?"READY":state.equals("DEAD")?"FAILED":"PENDING",job.invoice());
        });
    }

    public Optional<byte[]> download(Actor actor,long id) throws IOException {
        if(!actor.sells())throw Rejection.forbidden();
        String state=db.queryForList("""
                select i.pdf_status from invoices i join sales s on s.id=i.sale_id
                where i.id=? and (s.cashier_id=? or ?)
                """,String.class,id,actor.id(),actor.manages()).stream().findFirst().orElseThrow(Rejection::missing);
        if(state.equals("PENDING"))return Optional.empty();
        if(!state.equals("READY")||!Files.exists(root.resolve(id+".pdf")))
            throw new Rejection(503,"PROVIDER_UNAVAILABLE","Request a new render.");
        return Optional.of(Files.readAllBytes(root.resolve(id+".pdf")));
    }

    @Transactional
    public Intents.Result<Queued> retry(Actor actor,long id,UUID key) {
        if(!actor.manages())throw Rejection.forbidden();
        return intents.execute(actor.id(),"PDF/"+id,key,id,Queued.class,202,Queued::id,ignored->{
            if(!actor.manages())throw Rejection.forbidden();
        },()->{
            if(db.update("""
                update outbox_events set state='PENDING',attempts=0,next_attempt_at=now(),last_error_code=null
                where type='INVOICE_PDF' and aggregate_id=? and state in ('DEAD','SENT')
                """,id)!=1)throw new Rejection(409,"INVALID_TRANSITION","Job already pending or missing.");
            db.update("update invoices set pdf_status='PENDING' where id=?",id);
            return new Queued(id,"PENDING");
        });
    }
}
