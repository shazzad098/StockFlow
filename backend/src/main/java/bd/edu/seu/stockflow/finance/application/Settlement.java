package bd.edu.seu.stockflow.finance.application;

import bd.edu.seu.stockflow.platform.domain.Money;
import bd.edu.seu.stockflow.platform.web.Rejection;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(propagation=Propagation.MANDATORY)
public class Settlement {
    private final JdbcTemplate db;
    public Settlement(JdbcTemplate db){this.db=db;}

    public long record(long actor,String direction,Long customer,Long supplier,String method,String amount,String reference){
        if(method==null||!Set.of("CASH","BANK","BKASH","NAGAD").contains(method)||
           (!method.equals("CASH")&&(reference==null||reference.isBlank())))throw Rejection.invalid();
        try {
            return db.queryForObject("""
                insert into payments(actor_id,direction,customer_id,supplier_id,method,amount,provider_ref)
                values(?,?,?,?,?,?,?) returning id
                """,Long.class,actor,direction,customer,supplier,method,Money.payable(amount),
                reference==null||reference.isBlank()?null:reference.strip());
        } catch(DuplicateKeyException e){
            throw new Rejection(409,"DUPLICATE_REFERENCE","Payment reference already used.");
        }
    }

    public void initial(long actor,Long customer,long sale,String method,String amount,String reference) {
        if(Money.payable(amount).signum()==0)return;
        long payment=record(actor,"IN",customer,null,method,amount,reference);
        db.update("insert into payment_allocations(payment_id,sale_id,amount) values(?,?,?)",payment,sale,Money.payable(amount));
    }
}
