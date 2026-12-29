package example.shop.paymentevents;

import example.shop.checkoutevents.OrderOnHold;
import org.jmolecules.event.types.DomainEvent;

/** Test-only payment event that carries a checkout event, so the two events modules depend on each other. */
public record PaymentRetried(OrderOnHold hold) implements DomainEvent {
}
