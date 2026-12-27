package bd.edu.seu.stockflow.platform.pdf;

import bd.edu.seu.stockflow.sales.application.SalesService.Snapshot;
import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import java.awt.Color;
import java.awt.font.TextLayout;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Component;

@Component
public class OpenPdfRenderer implements InvoiceRenderer {
    private static final Color INK=new Color(17,44,70);
    private static final Color TEAL=new Color(0,119,111);
    private static final Color LIGHT=new Color(241,247,248);
    private final Clock clock;
    public OpenPdfRenderer(Clock clock){this.clock=clock;}

    private static Font font(int size,boolean bold,Color color){
        return FontFactory.getFont(FontFactory.HELVETICA,size,bold?Font.BOLD:Font.NORMAL,color);
    }
    private static PdfPTable table(float... widths){
        var table=new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setSpacingAfter(16);
        table.setSplitLate(false);
        return table;
    }
    private static PdfPCell cell(String text,int size,boolean bold,Color ink,Color bg,boolean right){
        var cell=new PdfPCell(new Phrase(text,font(size,bold,ink)));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(8);
        cell.setLeading(0,1.3f);
        cell.setBackgroundColor(bg);
        if(right)cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        return cell;
    }

    // Complex scripts need shaping. Draw Java TextLayout outlines instead of dropping glyphs
    // through a Latin-only PDF encoding. Keep ordinary Latin invoice fields selectable.
    private static PdfPCell label(PdfWriter writer,String value,int size,boolean bold,Color ink,Color bg,int width){
        if(value.chars().allMatch(ch->ch<=255))return cell(value,size,bold,ink,bg,false);
        var font=new java.awt.Font("Dialog",bold?java.awt.Font.BOLD:java.awt.Font.PLAIN,size);
        var context=new java.awt.font.FontRenderContext(null,true,true);
        var source=new java.text.AttributedString(value);
        source.addAttribute(java.awt.font.TextAttribute.FONT,font);
        var measure=new java.awt.font.LineBreakMeasurer(source.getIterator(),context);
        var lines=new java.util.ArrayList<TextLayout>();
        while(measure.getPosition()<value.length())lines.add(measure.nextLayout(width));
        int height=(size+6)*lines.size()+5;
        var template=writer.getDirectContent().createTemplate(width,height);
        var graphics=template.createGraphicsShapes(width,height);
        graphics.setColor(ink);
        int y=size+2;
        for(var line:lines){line.draw(graphics,0,y);y+=size+6;}
        graphics.dispose();
        var result=cell("",size,bold,ink,bg,false);
        result.addElement(Image.getInstance(template));
        return result;
    }
    private static void amount(PdfPTable table,String title,String value,boolean highlight){
        Color bg=highlight?TEAL:LIGHT;
        Color ink=highlight?Color.WHITE:INK;
        table.addCell(cell(title,10,highlight,ink,bg,false));
        table.addCell(cell(value,10,true,ink,bg,true));
    }

    @Override
    public void render(Snapshot invoice,OutputStream stream) throws IOException {
        var document=new Document(PageSize.A4,40,40,44,54);
        var writer=PdfWriter.getInstance(document,stream);
        writer.setPageEvent(new PdfPageEventHelper(){
            @Override public void onEndPage(PdfWriter writer,Document doc) {
                ColumnText.showTextAligned(writer.getDirectContent(),Element.ALIGN_RIGHT,
                    new Phrase(invoice.number()+"    /    Page "+writer.getPageNumber(),font(9,false,INK)),555,27,0);
            }
        });
        document.open();
        try {
            var title=table(3,2);
            title.addCell(label(writer,invoice.shop(),19,true,Color.WHITE,INK,285));
            title.addCell(cell("INVOICE",18,true,Color.WHITE,INK,true));
            title.addCell(label(writer,invoice.shopAddress(),10,false,INK,LIGHT,285));
            title.addCell(cell(invoice.number(),12,true,TEAL,LIGHT,true));
            document.add(title);
            var date=DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm",java.util.Locale.ENGLISH)
                    .withZone(clock.getZone()).format(invoice.issuedAt());
            var parties=table(1,1);
            parties.addCell(cell("BILL TO",9,true,TEAL,Color.WHITE,false));
            parties.addCell(cell("ISSUED IN DHAKA",9,true,TEAL,Color.WHITE,true));
            parties.addCell(label(writer,invoice.buyer(),12,true,INK,Color.WHITE,230));
            parties.addCell(cell(date,11,false,INK,Color.WHITE,true));
            parties.addCell(label(writer,"Cashier: "+invoice.cashier(),10,false,INK,Color.WHITE,230));
            parties.addCell(cell("Currency: BDT",10,false,INK,Color.WHITE,true));
            document.add(parties);
            var quote=invoice.quote();
            var lines=table(37,8,15,14,11,15);
            int col=0;
            for(String header:new String[]{"Item / SKU","Qty","Unit","Discount","VAT","Net"})
                lines.addCell(cell(header,9,true,Color.WHITE,INK,col++>0));
            lines.setHeaderRows(1);
            int row=0;
            for(var item:quote.lines()){
                var bg=row++%2==0?LIGHT:Color.WHITE;
                lines.addCell(label(writer,item.sku()+"  "+item.label(),10,true,INK,bg,170));
                var off=new java.math.BigDecimal(item.lineDiscount()).add(new java.math.BigDecimal(item.allocatedDiscount()));
                for(String number:new String[]{String.valueOf(item.quantity()),item.unitPrice(),off.toPlainString(),item.vat(),item.netAmount()})
                    lines.addCell(cell(number,9,false,INK,bg,true));
            }
            document.add(lines);
            var totals=table(3,2);
            totals.setWidthPercentage(60);
            totals.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totals.setKeepTogether(true);
            amount(totals,"Subtotal",quote.subtotal(),false);
            amount(totals,"Line discounts",quote.lineDiscount(),false);
            amount(totals,"Invoice discount",quote.invoiceDiscount(),false);
            amount(totals,"VAT ("+invoice.rate()+"%)",quote.vat(),false);
            amount(totals,"Delivery",quote.deliveryFee(),false);
            amount(totals,"Total BDT",quote.total(),true);
            amount(totals,"Paid at issue",quote.paid(),false);
            amount(totals,"Due at issue",quote.due(),false);
            document.add(totals);
        } finally { document.close(); }
    }
}
