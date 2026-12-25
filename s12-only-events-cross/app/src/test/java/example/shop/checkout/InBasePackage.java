package example.shop.checkout;

/** Test-only class directly in checkout's base package, where Modulith would expose it to the other slices. */
public record InBasePackage(String customerId) {
}
