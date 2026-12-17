package example.shop.checkout.internal;

import example.shop.events.payment.PaymentFailed;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Where checkout would mark the order as unpaid. */
@Component
class PaymentFailedListener {

    @ApplicationModuleListener
    void on(PaymentFailed event) {
    }
}
