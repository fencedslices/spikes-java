package example.shop.payment;

import example.shop.checkout.OrderPlaced;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class PaymentListener {

    private final ChargeRepository charges;

    PaymentListener(ChargeRepository charges) {
        this.charges = charges;
    }

    @ApplicationModuleListener
    void on(OrderPlaced event) {
        charges.save(new Charge(null, event.orderId(), event.totalCents()));
    }
}
