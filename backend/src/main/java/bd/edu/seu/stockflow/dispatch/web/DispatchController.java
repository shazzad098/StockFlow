package bd.edu.seu.stockflow.dispatch.web;

import bd.edu.seu.stockflow.dispatch.application.Dispatch;
import bd.edu.seu.stockflow.dispatch.application.Dispatch.*;
import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.web.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class DispatchController {
    private final Dispatch service;
    public DispatchController(Dispatch service){this.service=service;}

    @GetMapping("/deliveries/drivers")
    public List<Driver> drivers(@AuthenticationPrincipal Actor actor){return service.drivers(actor);}

    @GetMapping({"/deliveries","/map/{layer}"})
    public PageResponse<Stop> list(@AuthenticationPrincipal Actor actor,@PathVariable(required=false) String layer,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
            @RequestParam(required=false) String state,@RequestParam(required=false) Long driverId,
            @RequestParam(required=false) LocalDate date,@RequestParam(required=false) String district,
            @RequestParam(required=false) String bbox) {
        return service.list(actor,new PageResponse.Window(page,size),new Filters(state,driverId,date,district,bbox),layer);
    }

    @GetMapping("/deliveries/{id}")
    public Stop detail(@AuthenticationPrincipal Actor actor,@PathVariable long id){return service.get(actor,id);}

    @PatchMapping("/deliveries/{id}/status")
    public ResponseEntity<Event> update(@AuthenticationPrincipal Actor actor,@PathVariable long id,
            @RequestHeader(name="Idempotency-Key",required=false) String header,@Valid @RequestBody Change body) {
        return CommandResponse.send(service.change(actor,id,Intents.key(header),body),null);
    }
}
