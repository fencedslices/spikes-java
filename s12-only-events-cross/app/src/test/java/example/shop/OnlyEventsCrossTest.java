package example.shop;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.tngtech.archunit.core.importer.ImportOption;
import example.shop.checkout.OrderPlaced;
import org.jmolecules.event.annotation.DomainEvent;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.VerificationOptions;
import org.springframework.modulith.core.Violations;

/**
 * A slice exposes only its base package, and its base package holds only events. The test-only classes under
 * example.shop.payment.internal, example.shop.shipping and example.shop.checkout break that rule; they are left
 * out unless a test imports them on purpose.
 */
class OnlyEventsCrossTest {

    @Test
    void slicesExchangeOnlyEvents() {
        var modules = ApplicationModules.of(ShopApplication.class);
        var checkout = modules.getModuleByName("checkout").orElseThrow();
        var payment = modules.getModuleByName("payment").orElseThrow();
        assertThat(payment.getDirectDependencies(modules).contains(checkout)).isTrue();
        assertThat(checkout.isExposed(OrderPlaced.class)).isTrue();

        verifyStructure(modules);
    }

    @Test
    void injectingABeanFromCheckoutsInternalsFails() {
        var violation = "- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Checkout within module 'checkout'!";
        assertStructureViolations("payment/internal/InjectsCheckoutBean.class",
                violation,
                "InjectsCheckoutBean declares constructor InjectsCheckoutBean(Checkout) in (InjectsCheckoutBean.java:0)",
                violation,
                "Field <example.shop.payment.internal.InjectsCheckoutBean.checkout> has type"
                        + " <example.shop.checkout.internal.Checkout> in (InjectsCheckoutBean.java:0)",
                violation,
                "Constructor <example.shop.payment.internal.InjectsCheckoutBean.<init>(example.shop.checkout.internal.Checkout)>"
                        + " has parameter of type <example.shop.checkout.internal.Checkout> in (InjectsCheckoutBean.java:0)");
    }

    @Test
    void usingATypeFromCheckoutsInternalsFails() {
        assertUsesOrder("payment", "payment/internal/UsesCheckoutType.class", "example.shop.payment.internal.UsesCheckoutType");
    }

    @Test
    void aNewSliceThatDeclaresNothingIsRestrictedToo() {
        assertUsesOrder("shipping", "shipping/", "example.shop.shipping.internal.Shipping");
    }

    @Test
    void aClassInASlicesBasePackageThatIsNotAnEventFails() {
        assertStructureViolations("checkout/NotAnEvent.class",
                "- Class <example.shop.checkout.NotAnEvent> is not annotated with @DomainEvent in (NotAnEvent.java:0)");
    }

    /** The violations of a fixture whose method amountOf(Order) calls order.totalCents(). */
    private static void assertUsesOrder(String slice, String path, String fixture) {
        var violation = "- Module '" + slice + "' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!";
        var source = fixture.substring(fixture.lastIndexOf('.') + 1) + ".java";
        var method = "Method <" + fixture + ".amountOf(example.shop.checkout.internal.Order)>";
        assertStructureViolations(path,
                violation,
                "Order declares parameter Order.amountOf(Order) in (" + source + ":0)",
                violation,
                method + " calls method <example.shop.checkout.internal.Order.totalCents()> in (" + source + ":9)",
                violation,
                method + " has parameter of type <example.shop.checkout.internal.Order> in (" + source + ":0)");
    }

    /** The structure check fails for the main classes plus the given fixture, with exactly these message lines in any order. */
    private static void assertStructureViolations(String path, String... lines) {
        assertThatExceptionOfType(Violations.class)
                .isThrownBy(() -> verifyStructure(withTestClasses(path)))
                .satisfies(violations -> assertThat(violations.getMessage().lines()).containsExactlyInAnyOrder(lines));
    }

    /** Modulith's verify() plus one rule: every class directly in a slice's base package is an event. */
    private static void verifyStructure(ApplicationModules modules) {
        var basePackages = modules.stream().map(module -> module.getBasePackage().getName()).toArray(String[]::new);
        var onlyEventsInBasePackages = classes().that().resideInAnyPackage(basePackages)
                .should().beAnnotatedWith(DomainEvent.class);
        modules.verify(VerificationOptions.defaults().andAdditionalVerifications(onlyEventsInBasePackages));
    }

    /** The application's main classes plus the test-only classes under example/shop/ whose path starts with the given one. */
    private static ApplicationModules withTestClasses(String path) {
        var mainOnly = new ImportOption.DoNotIncludeTests();
        return ApplicationModules.of(ShopApplication.class,
                location -> mainOnly.includes(location) || location.contains("/example/shop/" + path));
    }
}
