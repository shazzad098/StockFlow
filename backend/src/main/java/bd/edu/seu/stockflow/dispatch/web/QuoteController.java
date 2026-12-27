package bd.edu.seu.stockflow.dispatch.web;

import bd.edu.seu.stockflow.dispatch.application.Destinations;
import bd.edu.seu.stockflow.identity.domain.Actor;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class QuoteController {
    private final Destinations destinations;
    public QuoteController(Destinations destinations){this.destinations=destinations;}
    @PostMapping("/api/v1/deliveries/quote")
    public Destinations.Quote quote(@AuthenticationPrincipal Actor actor,@Valid @RequestBody Destinations.Request body){
        return destinations.quote(actor,body);
    }
}
