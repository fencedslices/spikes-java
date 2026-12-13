package example.shop.payment;

import example.shop.checkout.Checkout;
import org.springframework.stereotype.Component;

/** Test-only class in payment's package that injects a bean from checkout's base package. */
@Component
class InjectsCheckoutBean {

    private final Checkout checkout;

    InjectsCheckoutBean(Checkout checkout) {
        this.checkout = checkout;
    }
}
