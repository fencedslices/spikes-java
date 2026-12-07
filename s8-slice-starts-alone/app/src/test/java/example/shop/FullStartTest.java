package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import example.sharedschema.TestDatabase;
import example.shop.checkout.Checkout;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Cross-slice: the whole application with the same __root migration and the imported checkout.yml. */
@SpringBootTest
@Import(TestDatabase.class)
class FullStartTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Checkout checkout;

    @Test
    void theApplicationsValueWinsOverTheImportedFile() {
        assertThat(jdbc.getMaxRows()).isEqualTo(1000);
    }

    @Test
    void anOrderReachesPaymentAndItsPublicationCompletes() {
        var orderId = checkout.placeOrder(4250);
        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.queryForObject(
                "SELECT count(*) FROM event_publication WHERE completion_date IS NOT NULL", Long.class) == 1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payment_charge WHERE order_id = ?", Long.class, orderId))
                .isEqualTo(1);
        assertThat(jdbc.queryForList(
                "SELECT version || ' ' || description FROM flyway_schema_history ORDER BY installed_rank", String.class))
                .containsExactly("1 event publication");
    }
}
