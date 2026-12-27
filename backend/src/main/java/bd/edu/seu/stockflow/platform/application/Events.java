package bd.edu.seu.stockflow.platform.application;

import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class Events {
    private final JdbcTemplate db;
    public Events(JdbcTemplate db){this.db=db;}

    public void audit(long actor,String action,String entity,long id) {
        var correlation=MDC.get("requestId");
        db.update("""
            insert into audit_logs(actor_id,action,entity_type,entity_id,correlation_id) values(?,?,?,?,?)
            """,actor,action,entity,id,correlation==null?UUID.randomUUID().toString():correlation);
    }
    public void queue(String type,long id) {
        db.update("""
            insert into outbox_events(event_key,type,aggregate_id) values(?,?,?) on conflict do nothing
            """,type+"-"+id,type,id);
    }
}
