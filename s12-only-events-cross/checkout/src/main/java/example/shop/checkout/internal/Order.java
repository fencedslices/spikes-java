package example.shop.checkout.internal;

import java.util.UUID;

/** A type below checkout's base package, so not exposed to other slices. */
public record Order(UUID id, String customerId, int totalCents) {
}
