package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import example.shop.checkout.CancelledBy;
import example.shop.checkout.Line;
import example.shop.checkout.OrderCancelled;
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
        UUID orderId = checkout.placeOrder("customer-17", 4250, "EUR");

        // Payment's listener, compiled against checkout-api only, received the event and stored a row.
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc
                .sql("SELECT total_cents FROM payment_received WHERE order_id = ?")
                .param(orderId).query(Integer.class).optional()).contains(4250));

        // The publication was stored and, with completion-mode=update, marked complete.
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc
                .sql("SELECT status FROM event_publication WHERE serialized_event LIKE ?")
                .param("%" + orderId + "%").query(String.class).single()).isEqualTo("COMPLETED"));

        Map<String, Object> row = jdbc.sql("SELECT * FROM event_publication WHERE serialized_event LIKE ?")
                .param("%" + orderId + "%").query().singleRow();
        System.out.println("event_publication row: " + row);
        assertThat(row.get("event_type")).isEqualTo(OrderPlaced.class.getName());
        assertThat(row.get("completion_date")).isNotNull();

        // The registry's Jackson 3 serializer wrote the generated class and reads it back.
        assertThat(serializer.getClass().getName()) // the Jackson 3 one, not ...events.jackson2.Jackson2EventSerializer
                .isEqualTo("org.springframework.modulith.events.jackson.JacksonEventSerializer");
        String json = (String) row.get("serialized_event");
        assertThat(json).contains("\"customerId\":\"customer-17\"", "\"currency\":\"EUR\"");
        OrderPlaced read = (OrderPlaced) serializer.deserialize(json, OrderPlaced.class);
        assertThat(read.getOrderId()).isEqualTo(orderId);
        assertThat(read.getTotalCents()).isEqualTo(4250);
    }

    @Test
    void theRegistryReadsListsBackUnmodifiable() {
        var lines = new ArrayList<>(List.of(new Line("sku-1")));
        var event = new OrderCancelled(UUID.randomUUID(), OrderCancelled.Reason.CUSTOMER, new CancelledBy("customer-17"), lines);

        var read = serializer.deserialize(serializer.serialize(event), OrderCancelled.class);
        assertThat(read).isEqualTo(event);
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> read.getLines().clear());

        // An event stored before it had a list.
        var withoutList = serializer.deserialize("{}", OrderCancelled.class);
        assertThat(withoutList.getLines()).isEmpty();
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> withoutList.getLines().add(new Line("sku-2")));
    }
}
