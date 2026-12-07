package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;

import example.shop.checkout.internal.Checkout;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * An event whose listener failed is published again when the application starts the next time
 * (spring.modulith.events.republish-outstanding-events-on-restart=true). The listener is made to fail
 * by renaming its table away during the first start.
 */
class RestartRepublishTest {

    @Test
    void outstandingPublicationIsRepublishedOnRestart() {
        try (var postgres = new PostgreSQLContainer("postgres:18-alpine")) {
            postgres.start();
            UUID orderId;

            try (var first = start(postgres)) {
                var jdbc = first.getBean(JdbcClient.class);
                jdbc.sql("ALTER TABLE payment_received RENAME TO payment_received_away").update();
                orderId = first.getBean(Checkout.class).placeOrder("customer-18", 990, "EUR");
                await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(status(jdbc, orderId)).isEqualTo("FAILED"));
                jdbc.sql("ALTER TABLE payment_received_away RENAME TO payment_received").update();
            }

            try (var second = start(postgres)) {
                var jdbc = second.getBean(JdbcClient.class);
                await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(status(jdbc, orderId)).isEqualTo("COMPLETED"));
                assertThat(jdbc.sql("SELECT total_cents FROM payment_received WHERE order_id = ?")
                        .param(orderId).query(Integer.class).single()).isEqualTo(990);
                System.out.println("republished after restart: " + jdbc
                        .sql("SELECT status, completion_attempts FROM event_publication WHERE serialized_event LIKE ?")
                        .param("%" + orderId + "%").query().singleRow());
            }
        }
    }

    private static ConfigurableApplicationContext start(PostgreSQLContainer postgres) {
        return new SpringApplicationBuilder(ShopApplication.class)
                .properties(
                        "spring.datasource.url=" + postgres.getJdbcUrl(),
                        "spring.datasource.username=" + postgres.getUsername(),
                        "spring.datasource.password=" + postgres.getPassword())
                .run();
    }

    private static String status(JdbcClient jdbc, UUID orderId) {
        return jdbc.sql("SELECT status FROM event_publication WHERE serialized_event LIKE ?")
                .param("%" + orderId + "%").query(String.class).single();
    }
}
