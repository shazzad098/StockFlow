package bd.edu.seu.stockflow.platform.pdf;

import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
@EnableScheduling
public class InvoicePoller {
    private final InvoiceJobs jobs;
    public InvoicePoller(InvoiceJobs jobs){this.jobs=jobs;}
    @Scheduled(fixedDelay=1000)
    public void poll(){
        for(int i=0;i<10;i++)if(!jobs.process(null))break;
    }
}
