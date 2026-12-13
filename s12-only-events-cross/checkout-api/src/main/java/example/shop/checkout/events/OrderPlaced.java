package example.shop.checkout.events;

import java.util.UUID;

public record OrderPlaced(UUID orderId, String customerId, int totalCents) {
}
