package bd.edu.seu.stockflow.sales.web;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.web.PageResponse;
import bd.edu.seu.stockflow.sales.application.SaleRead;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sales")
public class SaleReadController {
    private final SaleRead read;
    public SaleReadController(SaleRead read){this.read=read;}

    @GetMapping("/{id}")
    public SaleRead.Sale detail(@AuthenticationPrincipal Actor actor,@PathVariable long id) {
        return read.get(actor,id);
    }
    @GetMapping
    public PageResponse<SaleRead.Sale> list(@AuthenticationPrincipal Actor actor,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
        @RequestParam(required=false) Long customerId,@RequestParam(required=false) String q,
        @RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to) {
        return read.list(actor,new PageResponse.Window(page,size),customerId,q,from,to);
    }
}
