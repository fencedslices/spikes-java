package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import example.shop.checkout.Checkout;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Cross-slice: the whole application, its schema, the catalogue check for slice-prefixed tables and cross-slice foreign keys, and an order that reaches payment. */
@SpringBootTest
@Import(TestDatabase.class)
class FullStartTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    Checkout checkout;

    @Test
    void everySliceMigratesIntoItsOwnHistory() {
        System.out.println("S7 app: " + TestDatabase.tables(jdbc) + " "
                + TestDatabase.history(jdbc, "flyway_schema_history_checkout") + " "
                + TestDatabase.history(jdbc, "flyway_schema_history_payment"));
        assertThat(TestDatabase.tables(jdbc)).containsExactly("checkout_order", "flyway_schema_history_checkout",
                "flyway_schema_history_payment", "payment_charge");
        assertThat(TestDatabase.history(jdbc, "flyway_schema_history_checkout")).containsExactly("1 checkout order");
        assertThat(TestDatabase.history(jdbc, "flyway_schema_history_payment"))
                .containsExactly("0 << Flyway Baseline >>", "1 payment charge");
        assertThat(violations()).isEmpty();
    }

    @Test
    void catalogueCatchesCrossSliceForeignKeyAndUnprefixedTable() {
        var found = transaction.execute(status -> {
            status.setRollbackOnly(); // PostgreSQL DDL is transactional
            jdbc.execute("CREATE TABLE payment_refund (id BIGINT, order_id BIGINT REFERENCES checkout_order (id))");
            jdbc.execute("CREATE TABLE refund_note (id BIGINT)");
            return violations();
        });
        assertThat(found).containsExactlyInAnyOrder(
                "foreign key payment_refund_order_id_fkey links payment_refund to checkout_order",
                "table refund_note has no slice prefix");
    }

    @Test
    void anOrderReachesPayment() {
        var orderId = checkout.placeOrder(4250);
        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.queryForObject(
                "SELECT count(*) FROM payment_charge WHERE order_id = ?", Long.class, orderId) == 1);
    }

    List<String> violations() {
        var result = new ArrayList<>(jdbc.queryForList("""
                SELECT 'foreign key ' || c.conname || ' links ' || s.relname || ' to ' || t.relname
                FROM pg_constraint c JOIN pg_class s ON s.oid = c.conrelid JOIN pg_class t ON t.oid = c.confrelid
                WHERE c.contype = 'f' AND s.relnamespace = current_schema()::regnamespace
                  AND split_part(s.relname, '_', 1) <> split_part(t.relname, '_', 1)
                """, String.class));
        TestDatabase.tables(jdbc).stream()
                .filter(table -> !table.matches("(flyway_schema_history|checkout_|payment_).*"))
                .forEach(table -> result.add("table " + table + " has no slice prefix"));
        return result;
    }
}
