package example.shop.checkoutevents;

import java.util.UUID;

import org.jmolecules.event.types.DomainEvent;

public record OrderPlaced(UUID orderId, String customerId, int totalCents) implements DomainEvent {
}
