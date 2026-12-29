package example.shop.checkoutevents;

import example.shop.paymentevents.PaymentFailed;
import org.jmolecules.event.types.DomainEvent;

/** Test-only checkout event that carries a payment event. */
public record OrderOnHold(PaymentFailed cause) implements DomainEvent {
}
