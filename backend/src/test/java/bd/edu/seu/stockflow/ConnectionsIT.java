package bd.edu.seu.stockflow;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;

class ConnectionsIT extends PostgresITSupport {
    @Test
    void simultaneousTransactionsHaveSeparateSessions(@Autowired DataSource db) throws Exception {
        try (var first = db.getConnection(); var second = db.getConnection();
             var a = first.createStatement(); var b = second.createStatement()) {
            assertThat(first.getCatalog()).isEqualTo("stockflow_test");
            first.setAutoCommit(false);
            second.setAutoCommit(false);
            try (var x = a.executeQuery("select pg_backend_pid(), txid_current()");
                 var y = b.executeQuery("select pg_backend_pid(), txid_current()")) {
                assertThat(x.next() && y.next()).isTrue();
                assertThat(x.getInt(1)).isNotEqualTo(y.getInt(1));
                assertThat(x.getLong(2)).isNotEqualTo(y.getLong(2));
            } finally {
                first.rollback();
                second.rollback();
            }
        }
    }
}
