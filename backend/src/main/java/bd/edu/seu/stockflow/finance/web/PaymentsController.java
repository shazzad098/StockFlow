package bd.edu.seu.stockflow.finance.web;

import bd.edu.seu.stockflow.finance.application.Payments;
import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.web.CommandResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class PaymentsController {
    private final Payments payments;
    public PaymentsController(Payments payments){this.payments=payments;}
    @PostMapping("/api/v1/payments") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
    public ResponseEntity<Payments.Receipt> collect(@AuthenticationPrincipal Actor actor,
            @RequestHeader(value="Idempotency-Key",required=false) String header,@RequestBody @Valid Payments.Request body){
        var result=payments.collect(actor,Intents.key(header),body);
        return CommandResponse.send(result,"payments/"+result.body().id());
    }
}
