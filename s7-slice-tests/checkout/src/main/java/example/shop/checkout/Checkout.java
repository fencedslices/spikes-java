package example.shop.checkout;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Checkout {

    private final OrderRepository orders;
    private final ApplicationEventPublisher events;

    Checkout(OrderRepository orders, ApplicationEventPublisher events) {
        this.orders = orders;
        this.events = events;
    }

    @Transactional
    public long placeOrder(long totalCents) {
        var order = orders.save(new Order(null, totalCents));
        events.publishEvent(new OrderPlaced(order.id(), order.totalCents()));
        return order.id();
    }
}
