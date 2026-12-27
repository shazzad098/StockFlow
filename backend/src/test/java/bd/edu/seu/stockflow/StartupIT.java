package bd.edu.seu.stockflow;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;

class StartupIT extends PostgresITSupport {
    @Test
    void startsWebContext(@Autowired Clock clock) {
        assertThat(clock.getZone().getId()).isEqualTo("Asia/Dhaka");
    }
}

