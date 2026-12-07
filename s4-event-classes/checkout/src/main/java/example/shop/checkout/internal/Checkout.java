package example.shop.checkout.internal;

import java.time.Instant;
import java.util.UUID;

import example.shop.checkout.OrderPlaced;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Checkout's implementation. Public only so that the test in app can call it. */
@Service
public class Checkout {

    private final ApplicationEventPublisher events;

    Checkout(ApplicationEventPublisher events) {
        this.events = events;
    }

    @Transactional
    /** Returns the order id, not the event: the event object is shared with the listeners and must not be changed. */
    public UUID placeOrder(String customerId, int totalCents, String currency) {
        var event = new OrderPlaced()
                .withOrderId(UUID.randomUUID())
                .withCustomerId(customerId)
                .withTotalCents(totalCents)
                .withCurrency(currency)
                .withPlacedAt(Instant.now());
        events.publishEvent(event);
        return event.getOrderId();
    }
}
