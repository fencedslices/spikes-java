package example.retention.ordering;

import java.util.UUID;

/** Carries only an id: a kept publication then holds no personal data. */
public record OrderPlaced(UUID orderId) {
}
