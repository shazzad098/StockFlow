package bd.edu.seu.stockflow.purchasing.web;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.web.PageResponse;
import bd.edu.seu.stockflow.purchasing.application.Orders;
import bd.edu.seu.stockflow.purchasing.application.Orders.*;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/purchases")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
public class OrderController {
    private final Orders orders;
    public OrderController(Orders orders) { this.orders=orders; }

    @GetMapping
    public PageResponse<Order> list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
            @RequestParam(required=false) String state,@RequestParam(required=false) Long supplierId,
            @RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to) {
        return orders.list(new PageResponse.Window(page,size),supplierId,state,from,to);
    }

    @GetMapping("/{id}")
    public Order get(@PathVariable long id) { return orders.get(id); }

    @PostMapping
    public ResponseEntity<Order> draft(@AuthenticationPrincipal Actor actor,@Valid @RequestBody Draft body) {
        var order=orders.draft(actor,body);
        return ResponseEntity.created(URI.create("/api/v1/purchases/"+order.id())).body(order);
    }

    @PatchMapping("/{id}")
    public Order change(@AuthenticationPrincipal Actor actor,@PathVariable long id,@Valid @RequestBody Change body) {
        return orders.update(actor,id,body);
    }
}
