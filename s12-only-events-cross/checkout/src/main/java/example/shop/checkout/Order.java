package example.shop.checkout;

import java.util.UUID;

/** A type in checkout's base package, outside the events named interface. */
public record Order(UUID id, String customerId, int totalCents) {
}
