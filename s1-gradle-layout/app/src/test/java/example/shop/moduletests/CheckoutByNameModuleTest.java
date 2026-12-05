package example.shop.moduletests;

import static org.assertj.core.api.Assertions.assertThat;

import example.shop.checkout.Checkout;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.modulith.test.ApplicationModuleTest;

/** A module test outside the slice's package, naming the module. */
@Tag("module")
@ApplicationModuleTest(module = "checkout")
class CheckoutByNameModuleTest {

    @Autowired
    ApplicationContext context;

    @Test
    void bootstrapsOnlyCheckout() {
        assertThat(context.getBeanNamesForType(Checkout.class)).hasSize(1);
        assertThat(context.containsBean("payment")).isFalse();
    }
}
