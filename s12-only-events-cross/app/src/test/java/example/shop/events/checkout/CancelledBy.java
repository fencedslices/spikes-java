package example.shop.events.checkout;

import org.jmolecules.ddd.types.ValueObject;

/** Test-only top-level helper type of an event, marked as a value object. */
public record CancelledBy(String userId) implements ValueObject {
}
