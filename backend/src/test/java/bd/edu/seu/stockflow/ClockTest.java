package bd.edu.seu.stockflow;

import java.time.DateTimeException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClockTest {
    @Test
    void refusesInvalidShopZone() {
        assertThatThrownBy(() -> new StockFlowApplication().businessClock("Unknown"))
                .isInstanceOf(DateTimeException.class);
    }
}
