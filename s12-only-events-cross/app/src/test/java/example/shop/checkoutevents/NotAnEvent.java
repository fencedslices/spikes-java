package example.shop.checkoutevents;

/** Test-only top-level class among checkout's events that is neither an event nor a value object. */
public record NotAnEvent(String customerId) {
}
