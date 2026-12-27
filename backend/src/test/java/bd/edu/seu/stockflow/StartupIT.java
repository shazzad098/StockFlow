package bd.edu.seu.stockflow;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.autoconfigure.exclude=" +
        "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration," +
        "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration")
class StartupIT {
    @Test
    void startsWebContext(@Autowired Clock clock) {
        assertThat(clock.getZone().getId()).isEqualTo("Asia/Dhaka");
    }
}
