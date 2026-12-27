package bd.edu.seu.stockflow.sales.web;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.web.*;
import bd.edu.seu.stockflow.sales.application.*;
import bd.edu.seu.stockflow.sales.domain.Pricing.Cart;
import jakarta.validation.Valid;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sales")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
public class SalesController {
    private final SalesService sales;
    private final Quotes quotes;
    public SalesController(SalesService sales,Quotes quotes){this.sales=sales;this.quotes=quotes;}

    @PostMapping("/preview")
    public Quotes.Preview preview(@AuthenticationPrincipal Actor actor,@RequestBody @Valid Cart body) {
        return quotes.preview(actor,body);
    }

    @PostMapping
    public ResponseEntity<SalesService.Posted> checkout(@AuthenticationPrincipal Actor actor,
            @RequestHeader(value="Idempotency-Key",required=false) String header,@RequestBody @Valid Cart body) {
        var key=Intents.key(header);
        for(int attempt=0;attempt<3;attempt++){
            try {
                var result=sales.checkout(actor,key,body);
                return CommandResponse.send(result,"sales/"+result.body().id());
            } catch(PessimisticLockingFailureException ex) {
                if(attempt==2)break;
                try {Thread.sleep(ThreadLocalRandom.current().nextLong(15,65));}
                catch(InterruptedException e){Thread.currentThread().interrupt();break;}
            }
        }
        throw new Rejection(503,"LOCK_RETRY_EXHAUSTED","Retry the same intent.");
    }
}
