package example.shop.checkout;

/** Checkout's event, in checkout's API module so that other slices can depend on it alone. */
public record OrderPlaced(long orderId, long totalCents) {
}
