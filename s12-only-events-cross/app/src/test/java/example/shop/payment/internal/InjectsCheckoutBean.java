package example.shop.payment.internal;

import example.shop.checkout.internal.Checkout;
import org.springframework.stereotype.Component;

/** Test-only class in payment that injects a bean from checkout's internal package. */
@Component
class InjectsCheckoutBean {

    private final Checkout checkout;

    InjectsCheckoutBean(Checkout checkout) {
        this.checkout = checkout;
    }
}
