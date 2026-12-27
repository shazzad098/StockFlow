package bd.edu.seu.stockflow.sales.domain;

import bd.edu.seu.stockflow.platform.domain.*;
import bd.edu.seu.stockflow.platform.web.Rejection;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.*;
import java.util.*;

public final class Pricing {
    private Pricing() {}
    public record Item(@Positive long variantId,@Positive int quantity,String lineDiscount) {}
    public record Cart(@Positive Long customerId,@Positive Long warehouseId,
            @NotEmpty List<@Valid @NotNull Item> items,String invoiceDiscount,Long deliveryQuoteId,
            String method,String paid,String providerRef,String previewId,String tier) {}
    public record Product(long id,String sku,String label,String price,int available) {}
    public record Line(long variantId,String sku,String label,int quantity,int available,String unitPrice,
                       String lineDiscount,String allocatedDiscount,String netAmount,String vat) {}
    public record Quote(List<Line> lines,String subtotal,String lineDiscount,String invoiceDiscount,
                        String discount,String net,String vat,String deliveryFee,String total,String paid,String due) {}

    private static String amount(String value) {
        return Money.payable(value==null?"0.00":value).toPlainString();
    }

    public static Cart normalize(Cart input) {
        if(input.items()==null||input.items().isEmpty()) throw Rejection.invalid();
        var lines=new TreeMap<Long,Item>(); var original=new HashMap<Long,String>();
        for(var raw:input.items()) {
            if(raw==null||raw.quantity()<=0||raw.variantId()<=0)throw Rejection.invalid();
            var previous=lines.get(raw.variantId());
            String discount=amount(raw.lineDiscount());
            original.putIfAbsent(raw.variantId(),discount); int quantity=raw.quantity();
            if(previous!=null) {
                if(!original.get(raw.variantId()).equals(discount) || previous.quantity()>Integer.MAX_VALUE-quantity)
                    throw Rejection.invalid();
                quantity+=previous.quantity();
                discount=Money.payable(discount).add(Money.payable(previous.lineDiscount())).toPlainString();
            }
            lines.put(raw.variantId(),new Item(raw.variantId(),quantity,discount));
        }
        String tier=input.tier()==null?"RETAIL":input.tier();
        if(!Set.of("RETAIL","WHOLESALE").contains(tier))throw Rejection.invalid();
        return new Cart(input.customerId(),input.warehouseId(),List.copyOf(lines.values()),amount(input.invoiceDiscount()),
                input.deliveryQuoteId(),input.method(),amount(input.paid()),
                input.providerRef()==null||input.providerRef().isBlank()?null:input.providerRef().strip(),
                input.previewId(),tier);
    }

    public static Quote price(Cart cart,Map<Long,Product> products,BigDecimal rate,BigDecimal fee,
                              BigDecimal open,BigDecimal limit,boolean manager) {
        if(rate.signum()<0||rate.compareTo(new BigDecimal("100"))>0||fee.signum()<0)throw Rejection.invalid();
        var bases=new ArrayList<BigDecimal>();
        var subtotal=BigDecimal.ZERO;
        var lineDiscount=BigDecimal.ZERO;
        var invoice=Money.payable(cart.invoiceDiscount());
        for(var item:cart.items()){
            Product sku=products.get(item.variantId());
            if(sku==null||item.quantity()<=0)throw Rejection.invalid();
            var gross=Money.payable(sku.price()).multiply(BigDecimal.valueOf(item.quantity()));
            var discount=Money.payable(item.lineDiscount());
            if(discount.compareTo(gross)>0)throw Rejection.invalid();
            subtotal=subtotal.add(gross);
            lineDiscount=lineDiscount.add(discount);
            bases.add(gross.subtract(discount));
        }
        if(!manager&&(invoice.signum()>0||lineDiscount.signum()>0))throw Rejection.forbidden();
        var shares=Shares.split(bases,invoice,true);
        var net=subtotal.subtract(lineDiscount).subtract(invoice);
        var tax=net.multiply(rate).movePointLeft(2).setScale(2,RoundingMode.HALF_UP);
        var taxable=new ArrayList<BigDecimal>();
        for(int i=0;i<bases.size();i++)taxable.add(bases.get(i).subtract(shares.get(i)));
        var taxes=Shares.split(taxable,tax,true);
        var lines=new ArrayList<Line>();
        for(int i=0;i<cart.items().size();i++){
            var item=cart.items().get(i);
            var sku=products.get(item.variantId());
            lines.add(new Line(sku.id(),sku.sku(),sku.label(),item.quantity(),sku.available(),sku.price(),
                    item.lineDiscount(),Money.format(shares.get(i)),Money.format(taxable.get(i)),Money.format(taxes.get(i))));
        }
        var total=net.add(tax).add(fee);
        var paid=cart.paid()==null?total:Money.payable(cart.paid());
        var due=total.subtract(paid);
        if(due.signum()<0 || total.precision()>18)throw Rejection.invalid();
        if(due.signum()>0 && (cart.customerId()==null || open.add(due).compareTo(limit)>0))
            throw new Rejection(422,"CREDIT_LIMIT","Select a registered buyer with enough credit or increase payment.");
        return new Quote(List.copyOf(lines),Money.format(subtotal),Money.format(lineDiscount),Money.format(invoice),
                Money.format(lineDiscount.add(invoice)),Money.format(net),Money.format(tax),Money.format(fee),
                Money.format(total),Money.format(paid),Money.format(due));
    }
}
