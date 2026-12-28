package example.shop.payment;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Payment's aggregate. Spring Modulith needs a class in the slice's main code to see the module. */
@Table("payment_charge")
record Charge(@Id Long id, long orderId) {
}
