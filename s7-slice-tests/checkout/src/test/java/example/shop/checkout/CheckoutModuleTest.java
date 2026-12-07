package example.shop.checkout;

import org.springframework.util.ClassUtils;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import example.shop.CheckoutTestApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;

/** The modules seen from the test-only application class, and checkout started alone. */
@ApplicationModuleTest
@Import(TestDatabase.class)
class CheckoutModuleTest {

    @Autowired
    Checkout checkout;

    @Autowired
    ApplicationContext context;

    @Test
    void detectsOnlyCheckout() {
        var modules = ApplicationModules.of(CheckoutTestApplication.class);
        System.out.println(modules);
        assertThat(modules.stream().map(module -> module.getIdentifier().toString())).containsExactly("checkout");
        modules.verify();
    }

    @Test
    void startsOnlyTheSlicesBeans() {
        assertThat(Arrays.stream(context.getBeanDefinitionNames()).filter(name -> context.getType(name) != null
                && context.getType(name).getName().startsWith("example.shop")))
                .containsExactlyInAnyOrder("checkoutTestApplication", "checkout", "orderRepository",
                        TestDatabase.class.getName());
    }

    @Test
    void placingAnOrderPublishesOrderPlaced(Scenario scenario) {
        scenario.stimulate(() -> checkout.placeOrder(4250))
                .andWaitForEventOfType(OrderPlaced.class)
                .toArriveAndVerify(event -> assertThat(event.totalCents()).isEqualTo(4250));
    }

    @Test
    void classPathHoldsNoOtherSlice() {
        assertThat(ClassUtils.isPresent("example.shop.payment.PaymentListener", null)).isFalse();
    }
}
