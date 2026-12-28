// Checkout owns checkout_order. Only its migration is needed here: payment does not depend on checkout.
plugins {
    id("shop.slice")
}
