package example.shop;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.stream.Stream;

import com.tngtech.archunit.core.importer.ImportOption;
import example.shop.checkout.OrderPlaced;
import org.jmolecules.ddd.types.ValueObject;
import org.jmolecules.event.types.DomainEvent;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.VerificationOptions;
import org.springframework.modulith.core.Violations;

/**
 * A slice exposes only its base package, and its base package holds only events and their helper types. The
 * test-only classes under example.shop.payment.internal and example.shop.checkout are left out unless a test
 * imports them on purpose.
 */
class OnlyEventsCrossTest {

    private static final ImportOption MAIN_ONLY = new ImportOption.DoNotIncludeTests();

    @Test
    void slicesExchangeOnlyEvents() {
        var modules = ApplicationModules.of(ShopApplication.class);
        var checkout = modules.getModuleByName("checkout").orElseThrow();
        var payment = modules.getModuleByName("payment").orElseThrow();
        assertThat(payment.getDirectDependencies(modules).contains(checkout)).isTrue();
        assertThat(checkout.isExposed(OrderPlaced.class)).isTrue();
        assertThat(checkout.getPublishedEvents()).extracting(event -> event.getType().getName())
                .containsExactly(OrderPlaced.class.getName());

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
        var violation = "- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!";
        assertStructureViolations("payment/internal/UsesCheckoutType.class",
                violation,
                "Order declares parameter Order.amountOf(Order) in (UsesCheckoutType.java:0)",
                violation,
                "Method <example.shop.payment.internal.UsesCheckoutType.amountOf(example.shop.checkout.internal.Order)>"
                        + " has parameter of type <example.shop.checkout.internal.Order> in (UsesCheckoutType.java:0)");
    }

    @Test
    void aClassInASlicesBasePackageThatIsNotAnEventFails() {
        assertStructureViolations("checkout/NotAnEvent.class",
                "- Class <example.shop.checkout.NotAnEvent> does not implement org.jmolecules.ddd.types.ValueObject in (NotAnEvent.java:0)"
                        + " and Class <example.shop.checkout.NotAnEvent> does not implement org.jmolecules.event.types.DomainEvent in (NotAnEvent.java:0)"
                        + " and Class <example.shop.checkout.NotAnEvent> is not annotated with @DomainEvent in (NotAnEvent.java:0)");
    }

    @Test
    void anAnnotatedEventWithANestedTypeAValueObjectAndAPackageInfoPasses() {
        var modules = withTestClasses("checkout/OrderCancelled", "checkout/CancelledBy.class", "checkout/package-info.class");
        assertThat(modules.getModuleByName("checkout").orElseThrow().getPublishedEvents())
                .extracting(event -> event.getType().getSimpleName())
                .containsExactlyInAnyOrder("OrderPlaced", "OrderCancelled");

        assertThatCode(() -> verifyStructure(modules)).doesNotThrowAnyException();
    }

    @Test
    void slicesWithoutEventsPass() {
        var modules = ApplicationModules.of(ShopApplication.class,
                location -> MAIN_ONLY.includes(location) && !location.contains("/example/shop/checkout/OrderPlaced"));
        assertThat(modules.getModuleByName("checkout").orElseThrow().getPublishedEvents()).isEmpty();

        assertThatCode(() -> verifyStructure(modules)).doesNotThrowAnyException();
    }

    /** The structure check fails for the main classes plus the given fixture, with exactly these message lines in any order. */
    private static void assertStructureViolations(String path, String... lines) {
        assertThatExceptionOfType(Violations.class)
                .isThrownBy(() -> verifyStructure(withTestClasses(path)))
                .satisfies(violations -> assertThat(violations.getMessage().lines()).containsExactlyInAnyOrder(lines));
    }

    /** Modulith's verify() plus one rule: top-level classes directly in a slice's base package are events or value objects. */
    private static void verifyStructure(ApplicationModules modules) {
        var basePackages = modules.stream().map(module -> module.getBasePackage().getName()).toArray(String[]::new);
        var onlyEventsInBasePackages = classes().that().resideInAnyPackage(basePackages)
                .and().areTopLevelClasses().and().doNotHaveSimpleName("package-info")
                .should().implement(DomainEvent.class).orShould().implement(ValueObject.class)
                .orShould().beAnnotatedWith(org.jmolecules.event.annotation.DomainEvent.class)
                .allowEmptyShould(true);
        modules.verify(VerificationOptions.defaults().andAdditionalVerifications(onlyEventsInBasePackages));
    }

    /** The application's main classes plus the test-only classes under example/shop/ whose path starts with one of the given ones. */
    private static ApplicationModules withTestClasses(String... paths) {
        return ApplicationModules.of(ShopApplication.class, location -> MAIN_ONLY.includes(location)
                || Stream.of(paths).anyMatch(path -> location.contains("/example/shop/" + path)));
    }
}
