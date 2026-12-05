package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.modulith.test.ApplicationModuleTest;

/** A module test placed in the slice's package, but in app's test source set. */
@Tag("module")
@ApplicationModuleTest
class CheckoutModuleTest {

    @Autowired
    ApplicationContext context;

    @Test
    void bootstrapsOnlyCheckout() {
        assertThat(context.getBeanNamesForType(Checkout.class)).hasSize(1);
        assertThat(context.containsBean("payment")).isFalse();
        assertThat(context.getBean(Checkout.class).total(2, 3)).isEqualTo(5);
    }
}
