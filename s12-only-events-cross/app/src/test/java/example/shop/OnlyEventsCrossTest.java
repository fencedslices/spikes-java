package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.tngtech.archunit.core.importer.ImportOption;
import example.shop.checkout.events.OrderPlaced;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.Violations;

/**
 * Payment may depend on checkout only through checkout's "events" named interface. The two
 * test-only classes in example.shop.payment break that rule; they are left out of the application's
 * modules unless a test imports them on purpose.
 */
class OnlyEventsCrossTest {

    @Test
    void paymentUsesOnlyCheckoutsEvents() {
        var modules = ApplicationModules.of(ShopApplication.class);
        var checkout = modules.getModuleByName("checkout").orElseThrow();
        var payment = modules.getModuleByName("payment").orElseThrow();

        assertThat(payment.getDirectDependencies(modules).contains(checkout)).isTrue();
        assertThat(checkout.getNamedInterfaces().getByName("events").orElseThrow().contains(OrderPlaced.class)).isTrue();
        modules.verify();
    }

    @Test
    void injectingABeanFromCheckoutsBasePackageFailsVerify() {
        assertThatExceptionOfType(Violations.class)
                .isThrownBy(() -> withTestClass("InjectsCheckoutBean").verify())
                .withMessage("- Module 'payment' depends on module 'checkout' via example.shop.payment.InjectsCheckoutBean"
                        + " -> example.shop.checkout.Checkout. Allowed targets: checkout :: events.");
    }

    @Test
    void usingATypeFromCheckoutsBasePackageFailsVerify() {
        assertThatExceptionOfType(Violations.class)
                .isThrownBy(() -> withTestClass("UsesCheckoutType").verify())
                .withMessage("- Module 'payment' depends on module 'checkout' via example.shop.payment.UsesCheckoutType"
                        + " -> example.shop.checkout.Order. Allowed targets: checkout :: events.");
    }

    /** The application's main classes plus one test-only class from payment's package. */
    private static ApplicationModules withTestClass(String simpleName) {
        var mainOnly = new ImportOption.DoNotIncludeTests();
        return ApplicationModules.of(ShopApplication.class, location -> mainOnly.includes(location)
                || location.contains("/example/shop/payment/" + simpleName + ".class"));
    }
}
