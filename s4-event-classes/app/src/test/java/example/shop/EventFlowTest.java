package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.Map;

import example.shop.checkout.OrderPlaced;
import example.shop.checkout.internal.Checkout;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.core.EventSerializer;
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
    @Autowired EventSerializer serializer;

    @Test
    void generatedEventCrossesTheFenceAndIsStoredThenCompleted() {
        OrderPlaced sent = checkout.placeOrder("customer-17", 4250, "EUR");

        // 3. payment's listener (compiled against checkout-api only) received it and stored a row.
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc
                .sql("SELECT total_cents FROM payment_received WHERE order_id = ?")
                .param(sent.getOrderId()).query(Integer.class).optional()).contains(4250));

        // 3. The publication was stored and, with completion-mode=update, marked complete.
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc
                .sql("SELECT count(*) FROM event_publication WHERE completion_date IS NOT NULL AND serialized_event LIKE ?")
                .param("%" + sent.getOrderId() + "%").query(Integer.class).single()).isEqualTo(1));

        Map<String, Object> row = jdbc.sql("SELECT * FROM event_publication WHERE serialized_event LIKE ?")
                .param("%" + sent.getOrderId() + "%").query().singleRow();
        System.out.println("event_publication row: " + row);
        assertThat(row.get("event_type")).isEqualTo(OrderPlaced.class.getName());

        // 4. The registry's (Jackson 3) serializer wrote the generated class and reads it back equal.
        assertThat(serializer.getClass().getName()) // the Jackson 3 one, not ...events.jackson2.Jackson2EventSerializer
                .isEqualTo("org.springframework.modulith.events.jackson.JacksonEventSerializer");
        String json = (String) row.get("serialized_event");
        assertThat(json).contains("\"customerId\":\"customer-17\"", "\"currency\":\"EUR\"");
        assertThat(serializer.deserialize(json, OrderPlaced.class)).isEqualTo(sent);
    }
}
