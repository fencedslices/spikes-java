package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.core.EventPublicationRepository;

/** A plain data test in payment: the shared __root migration runs with payment's own, and the event registry stays out. */
@DataJdbcTest
class ChargeDataTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationContext context;

    @Test
    void runsTheRootAndThePaymentMigrationsIntoTheirOwnHistories() {
        var root = history("flyway_schema_history");
        var payment = history("flyway_schema_history_payment");
        System.out.println("payment data test: root history " + root + ", payment history " + payment);
        assertThat(root).containsExactly("1 event publication");
        // __root runs first, so payment's Flyway meets a schema that is not empty and writes a baseline row.
        assertThat(payment).containsExactly("0 << Flyway Baseline >>", "1 payment charge");
    }

    @Test
    void seesTheEventTableAndPaymentsTablesOnly() {
        var tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE' ORDER BY table_name""", String.class);
        System.out.println("payment data test: tables " + tables);
        assertThat(tables).containsExactly(
                "event_publication", "flyway_schema_history", "flyway_schema_history_payment", "payment_charge");
    }

    @Test
    void startsWithoutTheEventRegistryOrItsSchemaScript() {
        assertThat(context.getBeansOfType(EventPublicationRepository.class)).isEmpty();
        assertThat(context.containsBean("databaseSchemaInitializer")).isFalse();
    }

    private List<String> history(String table) {
        return jdbc.queryForList(
                "SELECT version || ' ' || description FROM " + table + " ORDER BY installed_rank", String.class);
    }
}
