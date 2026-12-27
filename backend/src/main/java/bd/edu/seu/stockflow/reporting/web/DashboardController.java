package bd.edu.seu.stockflow.reporting.web;

import bd.edu.seu.stockflow.reporting.application.Overview;
import java.time.LocalDate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
public class DashboardController {
    private final Overview overview;
    public DashboardController(Overview overview){this.overview=overview;}

    @GetMapping("/api/v1/dashboard") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public Overview.Dashboard dashboard(@RequestParam(required=false) LocalDate from,
                                         @RequestParam(required=false) LocalDate to) {
        return overview.dashboard(from,to);
    }
}
