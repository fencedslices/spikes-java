package example.shop.events.checkout;

import java.util.UUID;

import org.jmolecules.event.annotation.DomainEvent;

/** Test-only event marked by the annotation, with a nested type and a top-level helper type. */
@DomainEvent
public record OrderCancelled(UUID orderId, Reason reason, CancelledBy cancelledBy) {

    public enum Reason { CUSTOMER, PAYMENT_FAILED }
}
