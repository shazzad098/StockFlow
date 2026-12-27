package bd.edu.seu.stockflow.sales.web;

import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.application.Intents;
import bd.edu.seu.stockflow.platform.pdf.InvoiceJobs;
import bd.edu.seu.stockflow.platform.web.CommandResponse;
import java.io.IOException;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/invoices")
public class InvoiceController {
    private final InvoiceJobs jobs;
    public InvoiceController(InvoiceJobs jobs){this.jobs=jobs;}

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal Actor actor,@PathVariable long id) throws IOException {
        var document=jobs.download(actor,id);
        if(document.isEmpty())return ResponseEntity.accepted().header("Retry-After","2").build();
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore())
            .header("Content-Disposition","inline; filename=invoice-"+id+".pdf").body(document.get());
    }

    @PostMapping("/{id}/render")
    public ResponseEntity<InvoiceJobs.Queued> retry(@AuthenticationPrincipal Actor actor,@PathVariable long id,
            @RequestHeader(value="Idempotency-Key",required=false) String header) {
        return CommandResponse.send(jobs.retry(actor,id,Intents.key(header)),null);
    }
}
