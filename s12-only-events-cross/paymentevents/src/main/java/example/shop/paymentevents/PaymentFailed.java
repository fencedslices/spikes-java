package example.shop.paymentevents;

import java.util.UUID;

import org.jmolecules.event.types.DomainEvent;

public record PaymentFailed(UUID orderId) implements DomainEvent {
}
