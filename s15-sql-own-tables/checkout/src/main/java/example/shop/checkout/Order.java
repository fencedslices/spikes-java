package example.shop.checkout;

import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

/** Checkout's aggregate: an order with its lines. */
@Table("checkout_order")
record Order(@Id Long id, String customer,
        @MappedCollection(idColumn = "checkout_order", keyColumn = "line_no") List<OrderLine> lines) {
}
