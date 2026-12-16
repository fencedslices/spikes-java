package example.shop.checkout;

/** Test-only top-level class directly in checkout's base package that is neither an event nor a value object. */
public record NotAnEvent(String customerId) {
}
