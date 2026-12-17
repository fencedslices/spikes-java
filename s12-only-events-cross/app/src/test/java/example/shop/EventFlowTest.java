package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;

import example.shop.checkout.internal.Checkout;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
class EventFlowTest {

    // A bean, not a static @Container: the database then outlives the context, which the registry needs on shutdown.
    @TestConfiguration(proxyBeanMethods = false)
    static class Postgres {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18-alpine");
        }
    }

    @Autowired Checkout checkout;
    @Autowired JdbcClient jdbc;

    /** The registry holds one publication per event and listener, and completes it when the listener has returned. */
    @Test
    void anOrderReachesPaymentAndItsFailedPaymentReachesCheckout() {
        UUID orderId = checkout.placeOrder("customer-17", 4250);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc
                .sql("SELECT listener_id || ' ' || status FROM event_publication WHERE serialized_event LIKE ?")
                .param("%" + orderId + "%").query(String.class).list())
                .containsExactlyInAnyOrder(
                        "example.shop.payment.internal.PaymentListener.on(example.shop.events.checkout.OrderPlaced) COMPLETED",
                        "example.shop.checkout.internal.PaymentFailedListener.on(example.shop.events.payment.PaymentFailed) COMPLETED"));
    }
}
