package example.shop.checkout;

import org.springframework.data.relational.core.mapping.Table;

@Table("checkout_order_line")
record OrderLine(String product, int quantity) {
}
