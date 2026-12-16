package example.shop.checkout;

import java.util.UUID;

import org.jmolecules.event.annotation.DomainEvent;

@DomainEvent
public record OrderPlaced(UUID orderId, String customerId, int totalCents) {
}
