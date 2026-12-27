package bd.edu.seu.stockflow.inventory.web;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.inventory.application.StockRead;
import bd.edu.seu.stockflow.platform.web.PageResponse;
import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {
    private final StockRead read;
    public InventoryController(StockRead read){this.read=read;}

    @GetMapping @PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
    public PageResponse<StockRead.Stock> list(@AuthenticationPrincipal Actor actor,
            @RequestParam(required=false) Long warehouseId,@RequestParam(required=false) Long variantId,
            @RequestParam(required=false) String status,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return read.list(actor,new PageResponse.Window(page,size),warehouseId,variantId,status);
    }

    @GetMapping("/{id}/movements") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public PageResponse<StockRead.Movement> movements(@PathVariable long id,@RequestParam(required=false) String reason,
            @RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return read.movements(new PageResponse.Window(page,size),id,reason,from,to);
    }
}
