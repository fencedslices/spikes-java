package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** A plain data test in checkout: the shared __root migration runs with checkout's own. */
@DataJdbcTest
class OrderDataTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void runsTheRootAndTheCheckoutMigrationsIntoTheirOwnHistories() {
        var root = history("flyway_schema_history");
        var checkout = history("flyway_schema_history_checkout");
        System.out.println("checkout data test: root history " + root + ", checkout history " + checkout);
        assertThat(root).containsExactly("1 event publication");
        assertThat(checkout).containsExactly("0 << Flyway Baseline >>", "1 checkout order");
    }

    @Test
    void seesTheEventTableAndCheckoutsTablesOnly() {
        var tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE' ORDER BY table_name""", String.class);
        System.out.println("checkout data test: tables " + tables);
        assertThat(tables).containsExactly(
                "checkout_order", "event_publication", "flyway_schema_history", "flyway_schema_history_checkout");
    }

    private List<String> history(String table) {
        return jdbc.queryForList(
                "SELECT version || ' ' || description FROM " + table + " ORDER BY installed_rank", String.class);
    }
}
