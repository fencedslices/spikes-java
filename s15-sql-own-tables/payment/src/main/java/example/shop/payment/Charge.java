package example.shop.payment;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Embedded;
import org.springframework.data.relational.core.mapping.Table;

/** Payment's aggregate. */
@Table("payment_charge")
record Charge(@Id Long id, long orderId, @Embedded.Empty Money amount) {
}
