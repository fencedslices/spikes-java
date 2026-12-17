package example.shop.events.checkout;

import java.util.UUID;

import org.jmolecules.event.types.DomainEvent;

public record OrderPlaced(UUID orderId, String customerId, int totalCents) implements DomainEvent {
}
