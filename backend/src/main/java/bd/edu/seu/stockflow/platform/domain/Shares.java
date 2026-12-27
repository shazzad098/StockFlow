package bd.edu.seu.stockflow.platform.domain;

import bd.edu.seu.stockflow.platform.web.Rejection;
import java.math.*;
import java.util.*;

public final class Shares {
    private Shares() {}
    public static List<BigDecimal> split(List<BigDecimal> weights,BigDecimal amount,boolean capped) {
        var total=weights.stream().reduce(BigDecimal.ZERO,BigDecimal::add);
        if (amount.signum()<0 || (capped && amount.compareTo(total)>0) || total.signum()==0 && amount.signum()!=0)
            throw Rejection.invalid();
        var left=amount;
        var capacity=total;
        List<BigDecimal> shares=new ArrayList<>();
        for(var weight:weights) {
            capacity=capacity.subtract(weight);
            var share=weight.signum()==0?BigDecimal.ZERO:capacity.signum()==0?left:
                    amount.multiply(weight).divide(total,2,RoundingMode.HALF_UP).min(left);
            if(capped) share=share.min(weight).max(left.subtract(capacity));
            shares.add(share);
            left=left.subtract(share);
        }
        return List.copyOf(shares);
    }
}
