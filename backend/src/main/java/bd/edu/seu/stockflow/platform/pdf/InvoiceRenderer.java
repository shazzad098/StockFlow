package bd.edu.seu.stockflow.platform.pdf;

import bd.edu.seu.stockflow.sales.application.SalesService.Snapshot;
import java.io.IOException;
import java.io.OutputStream;

public interface InvoiceRenderer {
    void render(Snapshot invoice,OutputStream stream) throws IOException;
}
