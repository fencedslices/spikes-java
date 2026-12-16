package example.shop.payment.internal;

import example.shop.checkout.internal.Order;

/** Test-only class in payment that uses a type from checkout's internal package, not a bean. */
class UsesCheckoutType {

    int amountOf(Order order) {
        return order.totalCents();
    }
}
