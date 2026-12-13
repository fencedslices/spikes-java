package example.shop.shipping;

import example.shop.checkout.Order;

/** Test-only slice without a package-info: its dependencies are not restricted. */
class Shipping {

    int amountOf(Order order) {
        return order.totalCents();
    }
}
