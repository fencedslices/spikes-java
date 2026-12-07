package example.shop.checkout;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Checkout's aggregate. */
@Table("checkout_order")
record Order(@Id Long id, long totalCents) {
}
