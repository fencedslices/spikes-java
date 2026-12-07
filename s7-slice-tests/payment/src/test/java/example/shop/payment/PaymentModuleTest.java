package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import example.shop.PaymentTestApplication;
import example.shop.checkout.OrderPlaced;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;
import org.springframework.util.ClassUtils;

/** Payment started alone, with the test publishing checkout's event. */
@ApplicationModuleTest
@Import(TestDatabase.class)
class PaymentModuleTest {

    @Autowired
    ChargeRepository charges;

    @Autowired
    ApplicationContext context;

    @Test
    void detectsPaymentAndCheckoutMadeOfCheckoutApi() {
        var modules = ApplicationModules.of(PaymentTestApplication.class);
        System.out.println(modules);
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder("checkout", "payment");
        var checkout = modules.getModuleByName("checkout").orElseThrow();
        assertThat(checkout.contains(OrderPlaced.class)).isTrue();
        assertThat(checkout.getSpringBeans()).isEmpty();
        assertThat(modules.getModuleByName("payment").orElseThrow().getDirectDependencies(modules).contains(checkout))
                .isTrue();
        modules.verify();
    }

    @Test
    void startsOnlyTheSlicesBeans() {
        assertThat(Arrays.stream(context.getBeanDefinitionNames()).filter(name -> context.getType(name) != null
                && context.getType(name).getName().startsWith("example.shop")))
                .containsExactlyInAnyOrder("paymentTestApplication", "paymentListener", "chargeRepository",
                        TestDatabase.class.getName());
    }

    @Test
    void orderPlacedLeadsToACharge(Scenario scenario) {
        scenario.publish(new OrderPlaced(7, 4250))
                .andWaitForStateChange(() -> charges.findByOrderId(7))
                .andVerify(charge -> assertThat(charge).hasValueSatisfying(
                        c -> assertThat(c.amountCents()).isEqualTo(4250)));
    }

    @Test
    void classPathHoldsCheckoutsApiButNotItsImplementation() {
        assertThat(ClassUtils.isPresent("example.shop.checkout.OrderPlaced", null)).isTrue();
        assertThat(ClassUtils.isPresent("example.shop.checkout.Checkout", null)).isFalse();
    }
}
