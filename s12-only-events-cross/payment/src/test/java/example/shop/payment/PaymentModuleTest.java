package example.shop.payment;

import java.util.UUID;

import example.shop.events.checkout.OrderPlaced;
import example.shop.events.payment.PaymentFailed;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;

/** Payment alone, on its own class path. @ApplicationModuleTest runs Modulith's verify() before it starts the slice. */
@ApplicationModuleTest
class PaymentModuleTest {

    @Test
    void anOrderPlacedIsAnsweredWithPaymentFailed(Scenario scenario) {
        var orderId = UUID.randomUUID();
        scenario.publish(new OrderPlaced(orderId, "customer-17", 4250))
                .andWaitForEventOfType(PaymentFailed.class)
                .matching(event -> event.orderId().equals(orderId))
                .toArrive();
    }
}
