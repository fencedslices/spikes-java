package example.shop.payment;

import example.shop.checkout.OrderPlaced;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Sees only checkout-api: OrderPlaced is the generated class. */
@Component
class PaymentListener {

    private final JdbcClient jdbc;

    PaymentListener(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @ApplicationModuleListener
    void on(OrderPlaced event) {
        jdbc.sql("INSERT INTO payment_received (order_id, total_cents, currency) VALUES (?, ?, ?)")
                .params(event.getOrderId(), event.getTotalCents(), event.getCurrency())
                .update();
    }
}
