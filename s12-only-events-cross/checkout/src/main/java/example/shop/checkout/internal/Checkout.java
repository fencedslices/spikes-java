package example.shop.checkout.internal;

import java.util.UUID;

import example.shop.events.checkout.OrderPlaced;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A bean below checkout's base package, so not exposed to other slices. Public only so that the tests in app can use it. */
@Service
public class Checkout {

    private final ApplicationEventPublisher events;

    Checkout(ApplicationEventPublisher events) {
        this.events = events;
    }

    @Transactional
    public UUID placeOrder(String customerId, int totalCents) {
        var orderId = UUID.randomUUID();
        events.publishEvent(new OrderPlaced(orderId, customerId, totalCents));
        return orderId;
    }
}
