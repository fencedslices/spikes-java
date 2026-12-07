package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import example.shop.checkout.OrderPlaced;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.transaction.support.TransactionTemplate;

/** A module listener gets the very object the publisher created, not a copy. */
@SpringBootTest
@Import({EventFlowTest.Postgres.class, SameEventObjectTest.Capture.class})
class SameEventObjectTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Capture {
        @Bean
        CapturingListener capturingListener() {
            return new CapturingListener();
        }
    }

    static class CapturingListener {
        private final AtomicReference<OrderPlaced> received = new AtomicReference<>();

        @ApplicationModuleListener
        void on(OrderPlaced event) {
            received.set(event);
        }

        // The listener bean is a proxy, so its state is read through a method, not a field.
        OrderPlaced received() {
            return received.get();
        }
    }

    @Autowired ApplicationEventPublisher publisher;
    @Autowired TransactionTemplate transaction;
    @Autowired CapturingListener capture;

    @Test
    void aModuleListenerReceivesThePublishersVeryObject() {
        var event = new OrderPlaced().withOrderId(UUID.randomUUID()).withCustomerId("customer-19")
                .withTotalCents(100).withCurrency("EUR").withPlacedAt(Instant.now());
        transaction.executeWithoutResult(status -> publisher.publishEvent(event));

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(capture.received()).isSameAs(event));
    }
}
