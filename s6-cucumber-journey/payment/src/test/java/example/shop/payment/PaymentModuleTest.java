package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import example.shop.checkout.OrderPlaced;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;

/** Payment alone: a JUnit module test next to the Cucumber runs, in the same build. */
@ApplicationModuleTest
class PaymentModuleTest {

    @Autowired
    ChargeRepository charges;

    @Test
    void orderPlacedLeadsToACharge(Scenario scenario) {
        scenario.publish(new OrderPlaced(7, 4250))
                .andWaitForStateChange(() -> charges.findByOrderId(7))
                .andVerify(charge -> assertThat(charge).isPresent());
    }
}
