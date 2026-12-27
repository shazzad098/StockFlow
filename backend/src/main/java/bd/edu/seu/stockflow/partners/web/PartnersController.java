package bd.edu.seu.stockflow.partners.web;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.partners.application.Directory;
import bd.edu.seu.stockflow.partners.application.Directory.*;
import bd.edu.seu.stockflow.platform.web.PageResponse;
import bd.edu.seu.stockflow.platform.web.PageResponse.Window;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
public class PartnersController {
    private final Directory directory;
    public PartnersController(Directory directory) {this.directory=directory;}

    @GetMapping("/customers")
    public PageResponse<Customer> customers(@AuthenticationPrincipal Actor actor,@RequestParam(required=false) String q,
            @RequestParam(required=false) Type type,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
        return directory.customers(actor,new Window(page,size),q,type);
    }

    @PostMapping("/customers")
    public ResponseEntity<Customer> create(@AuthenticationPrincipal Actor actor,@Valid @RequestBody CustomerInput body) {
        var buyer=directory.customer(actor,null,body);
        return ResponseEntity.created(URI.create("/api/v1/customers/"+buyer.id())).body(buyer);
    }

    @PatchMapping("/customers/{id}")
    public Customer update(@AuthenticationPrincipal Actor actor,@PathVariable long id,@Valid @RequestBody CustomerInput body){
        return directory.customer(actor,id,body);
    }

    @PutMapping("/customers/{id}/location")
    public Customer pin(@AuthenticationPrincipal Actor actor,@PathVariable long id,@Valid @RequestBody Pin body) {
        return directory.pin(actor,id,body);
    }

    @PostMapping("/customers/{id}/addresses")
    public ResponseEntity<Map<String,Long>> address(@AuthenticationPrincipal Actor actor,@PathVariable long id,
                                                   @Valid @RequestBody Address body){
        long address=directory.add(actor,id,body);
        return ResponseEntity.created(URI.create("/api/v1/customers/"+id+"/addresses/"+address))
                .body(Map.of("addressId",address));
    }

    @GetMapping("/suppliers") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public PageResponse<Supplier> suppliers(@RequestParam(required=false) String q,@RequestParam(required=false) Long variantId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return directory.suppliers(new Window(page,size),q,variantId);
    }

    @PostMapping("/suppliers") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public ResponseEntity<Supplier> create(@AuthenticationPrincipal Actor actor,@Valid @RequestBody SupplierInput body){
        var supplier=directory.supplier(actor,null,body);
        return ResponseEntity.created(URI.create("/api/v1/suppliers/"+supplier.id())).body(supplier);
    }

    @PatchMapping("/suppliers/{id}") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Supplier update(@AuthenticationPrincipal Actor actor,@PathVariable long id,@Valid @RequestBody SupplierInput body){
        return directory.supplier(actor,id,body);
    }
}
