package example.shop.payment;

import example.shop.checkout.Order;

/** Test-only class in payment's package that uses a type from checkout's base package, not a bean. */
class UsesCheckoutType {

    int amountOf(Order order) {
        return order.totalCents();
    }
}
