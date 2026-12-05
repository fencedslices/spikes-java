package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import example.shop.PostgresContainer;
import example.shop.Schema;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ApplicationModuleTest;

/** Sub-question 2: a module test for checkout alone, with its own empty PostgreSQL. */
@ApplicationModuleTest
@Import(PostgresContainer.class)
class CheckoutModuleTests {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void onlyRootAndCheckoutMigrationsRun() {
        var tables = Schema.tables(jdbc);
        System.out.println("S2 tables in checkout module test: " + tables);

        assertThat(tables).containsExactlyInAnyOrder(
                "flyway_schema_history", "event_publication",
                "flyway_schema_history_checkout", "checkout_order");
    }
}
