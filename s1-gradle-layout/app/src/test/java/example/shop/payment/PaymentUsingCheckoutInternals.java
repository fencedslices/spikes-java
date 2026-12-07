package example.shop.payment;

import example.shop.checkout.internal.CartTotals;

/**
 * Test-only class in the payment module's package that reaches into checkout's internal package.
 * The payment slice itself cannot do this: it does not depend on checkout, so javac refuses it.
 */
class PaymentUsingCheckoutInternals {

    long total() {
        return new CartTotals().sum(1, 2);
    }
}
