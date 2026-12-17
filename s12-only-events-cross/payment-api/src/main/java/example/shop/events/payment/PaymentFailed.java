package example.shop.events.payment;

import java.util.UUID;

import org.jmolecules.event.types.DomainEvent;

public record PaymentFailed(UUID orderId) implements DomainEvent {
}
