package example.shop.payment.internal;

import example.shop.checkout.OrderPlaced;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Where payment would fill its own copy from checkout's events. */
@Component
class PaymentListener {

    @ApplicationModuleListener
    void on(OrderPlaced event) {
    }
}
