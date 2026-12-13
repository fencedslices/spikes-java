package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.tngtech.archunit.core.importer.ImportOption;
import example.shop.checkout.events.OrderPlaced;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModuleInformation;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.Violations;

/**
 * Slices may depend on each other only through an "events" named interface, and every slice must say
 * which ones it uses. The test-only classes under example.shop.payment, example.shop.audit and
 * example.shop.shipping break that rule; they are left out unless a test imports them on purpose.
 */
class OnlyEventsCrossTest {

    @Test
    void slicesExchangeOnlyEvents() {
        var modules = ApplicationModules.of(ShopApplication.class);
        var checkout = modules.getModuleByName("checkout").orElseThrow();
        var payment = modules.getModuleByName("payment").orElseThrow();
        assertThat(payment.getDirectDependencies(modules).contains(checkout)).isTrue();
        assertThat(checkout.getNamedInterfaces().getByName("events").orElseThrow().contains(OrderPlaced.class)).isTrue();

        modules.verify();
        everySliceDeclaresItsAllowedDependencies(modules);
    }

    @Test
    void injectingABeanFromCheckoutsBasePackageFailsVerify() {
        assertThatExceptionOfType(Violations.class)
                .isThrownBy(() -> withTestClasses("payment/InjectsCheckoutBean.class").verify())
                .withMessage("- Module 'payment' depends on module 'checkout' via example.shop.payment.InjectsCheckoutBean"
                        + " -> example.shop.checkout.Checkout. Allowed targets: checkout :: events.");
    }

    @Test
    void usingATypeFromCheckoutsBasePackageFailsVerify() {
        assertThatExceptionOfType(Violations.class)
                .isThrownBy(() -> withTestClasses("payment/UsesCheckoutType.class").verify())
                .withMessage("- Module 'payment' depends on module 'checkout' via example.shop.payment.UsesCheckoutType"
                        + " -> example.shop.checkout.Order. Allowed targets: checkout :: events.");
    }

    @Test
    void aSliceThatAllowsNothingCannotUseAnEvent() {
        assertThatExceptionOfType(Violations.class)
                .isThrownBy(() -> withTestClasses("audit/").verify())
                .withMessage("- Module 'audit' depends on named interface(s) 'checkout :: events' via example.shop.audit.AuditLog"
                        + " -> example.shop.checkout.events.OrderPlaced. Allowed targets: none.");
    }

    @Test
    void aSliceWithoutAllowedDependenciesPassesVerifyButNotTheDeclarationCheck() {
        var modules = withTestClasses("shipping/");
        assertThatCode(modules::verify).doesNotThrowAnyException();
        assertThatExceptionOfType(AssertionError.class)
                .isThrownBy(() -> everySliceDeclaresItsAllowedDependencies(modules))
                .withMessageStartingWith("[allowedDependencies of slice 'shipping']");
    }

    /** A slice without allowedDependencies is not restricted at all, so each slice must declare them. */
    private static void everySliceDeclaresItsAllowedDependencies(ApplicationModules modules) {
        modules.forEach(module -> assertThat(ApplicationModuleInformation.of(module.getBasePackage()).getDeclaredDependencies())
                .as("allowedDependencies of slice '%s'", module.getIdentifier())
                .doesNotContain(org.springframework.modulith.ApplicationModule.OPEN_TOKEN));
    }

    /** The application's main classes plus the test-only classes under example/shop/ whose path starts with the given one. */
    private static ApplicationModules withTestClasses(String path) {
        var mainOnly = new ImportOption.DoNotIncludeTests();
        return ApplicationModules.of(ShopApplication.class,
                location -> mainOnly.includes(location) || location.contains("/example/shop/" + path));
    }
}
