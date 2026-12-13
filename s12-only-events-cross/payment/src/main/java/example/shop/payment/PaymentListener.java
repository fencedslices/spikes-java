package example.shop.payment;

import example.shop.checkout.events.OrderPlaced;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Where payment would fill its own copy from checkout's events. */
@Component
class PaymentListener {

    @ApplicationModuleListener
    void on(OrderPlaced event) {
    }
}
