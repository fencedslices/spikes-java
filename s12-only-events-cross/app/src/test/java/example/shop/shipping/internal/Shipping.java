package example.shop.shipping.internal;

import example.shop.checkout.internal.Order;

/** Test-only slice that declares nothing and uses a type from checkout's internal package. */
class Shipping {

    int amountOf(Order order) {
        return order.totalCents();
    }
}
