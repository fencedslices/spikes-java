package example.shop.payment;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import example.shop.checkout.events.OrderPlaced;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Keeps payment's own copy of the amounts to collect, filled from checkout's events. */
@Component
class PaymentListener {

    private final Map<UUID, Integer> amountsDue = new ConcurrentHashMap<>();

    @ApplicationModuleListener
    void on(OrderPlaced event) {
        amountsDue.put(event.orderId(), event.totalCents());
    }
}
