package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.util.ClassUtils;

/** Cross-slice: the real application's modules, without the slices' test-only application classes. */
class ModularityTest {

    @Test
    void verifies() {
        var modules = ApplicationModules.of(ShopApplication.class);
        System.out.println(modules);

        assertThat(modules.stream().map(ApplicationModule::getIdentifier).map(Object::toString))
                .containsExactlyInAnyOrder("checkout", "payment");
        assertThat(ClassUtils.isPresent("example.shop.CheckoutTestApplication", null)).isFalse();
        assertThat(ClassUtils.isPresent("example.shop.PaymentTestApplication", null)).isFalse();
        modules.verify();
    }
}
