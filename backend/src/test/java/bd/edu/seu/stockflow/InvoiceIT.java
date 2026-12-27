package bd.edu.seu.stockflow;

import bd.edu.seu.stockflow.identity.domain.Role;
import bd.edu.seu.stockflow.platform.pdf.*;
import bd.edu.seu.stockflow.sales.application.SalesService;
import bd.edu.seu.stockflow.sales.domain.Pricing.*;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class InvoiceIT extends ShopFixture {
    @Autowired InvoiceJobs jobs;
    @Autowired SalesService sales;
    @MockitoSpyBean InvoiceRenderer renderer;

    @Test
    void losslessRetryAndReprint() throws Exception {
        var till=user(Role.CASHIER);
        var manager=user(Role.MANAGER);
        var item=sku();
        open(item,10,till.id());
        var sale=sales.checkout(till,UUID.randomUUID(),new Cart(null,null,List.of(new Item(item.variantId(),2,null)),
                null,null,"CASH","460.00",null,null,null)).body();
        long invoice=sale.invoiceId();
        doThrow(new IOException("offline")).doCallRealMethod().when(renderer).render(any(),any());
        assertThat(jobs.process(invoice)).isTrue();
        assertThat(jobs.download(till,invoice)).isEmpty();
        assertThat(stock(item)).isEqualTo(8);
        assertThat(db.queryForObject("select last_error_code from outbox_events where event_key=?",String.class,
                "INVOICE_PDF-"+invoice)).isEqualTo("PDF_FAILED");
        db.update("update outbox_events set next_attempt_at=now() where event_key=?","INVOICE_PDF-"+invoice);
        assertThat(jobs.process(invoice)).isTrue();
        byte[] original=jobs.download(till,invoice).orElseThrow();
        Files.write(Path.of("target/sample.pdf"),original);
        assertThatThrownBy(()->jobs.download(user(Role.CASHIER),invoice)).hasMessage("NOT_FOUND");
        db.update("update product_variants set retail_price=799.00 where id=?",item.variantId());
        jobs.retry(manager,invoice,UUID.randomUUID());
        assertThat(jobs.process(invoice)).isTrue();
        byte[] reprint=jobs.download(manager,invoice).orElseThrow();
        assertThat(extract(reprint)).isEqualTo(extract(original)).contains("230.00","460.00",sale.invoiceNumber())
                .doesNotContain("799.00");
        assertThat(db.queryForObject("select count(*) from payment_allocations where sale_id=?",Integer.class,sale.id())).isOne();
        assertThat(stock(item)).isEqualTo(8);
        reconcile();
    }

    private String extract(byte[] pdf) throws IOException {
        var reader=new PdfReader(pdf);
        try{return new PdfTextExtractor(reader).getTextFromPage(1);}
        finally{reader.close();}
    }
}
