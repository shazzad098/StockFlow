package bd.edu.seu.stockflow.purchasing.web;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.web.CommandResponse;
import bd.edu.seu.stockflow.purchasing.application.Receiving;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class ReceiptController {
    private final Receiving receiving;
    public ReceiptController(Receiving receiving) {this.receiving=receiving;}

    @PostMapping("/api/v1/purchases/{id}/receipts")
    public ResponseEntity<Receiving.Receipt> receive(@AuthenticationPrincipal Actor actor,@PathVariable long id,
            @RequestHeader(value="Idempotency-Key",required=false) String key,
            @RequestBody @Valid Receiving.Request body) {
        var result=receiving.post(actor,id,Intents.key(key),body);
        return CommandResponse.send(result,"purchases/"+id+"/receipts/"+result.body().receiptId());
    }
}
