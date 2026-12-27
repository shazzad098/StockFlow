package bd.edu.seu.stockflow.platform.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import bd.edu.seu.stockflow.platform.web.Rejection;

public record Money(BigDecimal amount) {
    public Money {
        amount=amount.setScale(2,RoundingMode.HALF_UP);
    }
    public static BigDecimal payable(String value) {
        if (value==null || !value.matches("[0-9]{1,16}\\.[0-9]{2}")) throw Rejection.invalid();
        return new BigDecimal(value);
    }
    public static BigDecimal cost(String value) {
        if (value==null || !value.matches("[0-9]{1,12}(\\.[0-9]{1,6})?")) throw Rejection.invalid();
        return new BigDecimal(value).setScale(6);
    }
    public static String format(BigDecimal value) {
        return new Money(value).amount.toPlainString();
    }
}
