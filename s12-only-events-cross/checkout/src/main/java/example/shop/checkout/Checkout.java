package example.shop.checkout;

import java.util.UUID;

import example.shop.checkout.events.OrderPlaced;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/** A bean in checkout's base package. */
@Service
public class Checkout {

    private final ApplicationEventPublisher events;

    Checkout(ApplicationEventPublisher events) {
        this.events = events;
    }

    public Order placeOrder(String customerId, int totalCents) {
        var order = new Order(UUID.randomUUID(), customerId, totalCents);
        events.publishEvent(new OrderPlaced(order.id(), customerId, totalCents));
        return order;
    }
}
