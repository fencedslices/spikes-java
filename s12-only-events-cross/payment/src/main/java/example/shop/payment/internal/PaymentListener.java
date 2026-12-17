package example.shop.payment.internal;

import example.shop.events.checkout.OrderPlaced;
import example.shop.events.payment.PaymentFailed;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Answers every order with a failed payment. */
@Component
class PaymentListener {

    private final ApplicationEventPublisher events;

    PaymentListener(ApplicationEventPublisher events) {
        this.events = events;
    }

    @ApplicationModuleListener
    void on(OrderPlaced event) {
        events.publishEvent(new PaymentFailed(event.orderId()));
    }
}
