package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** What the check relies on: payment's test database holds the event table and payment's own tables only. */
@DataJdbcTest
class PaymentTablesTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void holdsTheEventTableAndThisSlicesTablesOnly() {
        var tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE' ORDER BY table_name""", String.class);
        assertThat(tables).containsExactly(
                "event_publication", "flyway_schema_history", "flyway_schema_history_payment", "payment_charge");
    }
}
