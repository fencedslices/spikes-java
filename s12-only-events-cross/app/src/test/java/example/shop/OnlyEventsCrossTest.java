package example.shop;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.stream.Stream;

import com.tngtech.archunit.core.importer.ImportOption;
import org.jmolecules.ddd.types.ValueObject;
import org.jmolecules.event.types.DomainEvent;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.ApplicationModule;
import org.springframework.modulith.NamedInterface;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.VerificationOptions;
import org.springframework.modulith.core.Violations;

/**
 * Each slice's events live in example.shop.events.<slice>, and everything in example.shop.<slice> is private. The
 * test-only classes under example/shop/ are left out unless a test imports them on purpose.
 */
class OnlyEventsCrossTest {

    private static final ImportOption MAIN_ONLY = new ImportOption.DoNotIncludeTests();

    @Test
    void slicesThatListenToEachOtherPass() {
        var modules = ApplicationModules.of(ShopApplication.class);
        assertThat(dependencies("checkout", modules)).containsExactlyInAnyOrder("events.checkout", "events.payment");
        assertThat(dependencies("payment", modules)).containsExactlyInAnyOrder("events.payment", "events.checkout");
        assertThat(publishedEvents(modules)).containsExactlyInAnyOrder("OrderPlaced", "PaymentFailed");

        verifyStructure(modules);
    }

    @Test
    void injectingABeanFromCheckoutsInternalsFails() {
        var violation = "- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Checkout within module 'checkout'!";
        assertStructureViolations(withTestClasses("payment/internal/InjectsCheckoutBean.class"),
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
        assertStructureViolations(withTestClasses("payment/internal/UsesCheckoutType.class"),
                violation,
                "Order declares parameter Order.amountOf(Order) in (UsesCheckoutType.java:0)",
                violation,
                "Method <example.shop.payment.internal.UsesCheckoutType.amountOf(example.shop.checkout.internal.Order)>"
                        + " has parameter of type <example.shop.checkout.internal.Order> in (UsesCheckoutType.java:0)");
    }

    @Test
    void aClassAmongTheEventsThatIsNotAnEventFails() {
        assertStructureViolations(withTestClasses("events/checkout/NotAnEvent.class"),
                "- Class <example.shop.events.checkout.NotAnEvent> does not implement org.jmolecules.ddd.types.ValueObject in (NotAnEvent.java:0)"
                        + " and Class <example.shop.events.checkout.NotAnEvent> does not implement org.jmolecules.event.types.DomainEvent in (NotAnEvent.java:0)"
                        + " and Class <example.shop.events.checkout.NotAnEvent> is not annotated with @DomainEvent in (NotAnEvent.java:0)");
    }

    @Test
    void aClassInASlicesBasePackageFails() {
        assertStructureViolations(withTestClasses("checkout/InBasePackage.class"),
                "- Class <example.shop.checkout.InBasePackage> does reside in a package 'example.shop.*' in (InBasePackage.java:0)");
    }

    @Test
    void anAnnotatedEventWithANestedTypeAValueObjectAndAPackageInfoPass() {
        var modules = withTestClasses("events/checkout/OrderCancelled", "events/checkout/CancelledBy.class",
                "payment/package-info.class");
        assertThat(publishedEvents(modules)).containsExactlyInAnyOrder("OrderPlaced", "OrderCancelled", "PaymentFailed");

        assertThatCode(() -> verifyStructure(modules)).doesNotThrowAnyException();
    }

    @Test
    void openingASliceFails() {
        assertStructureViolations(withTestClasses("checkout/package-info.class", "payment/internal/UsesCheckoutType.class"),
                "- Class <example.shop.checkout.package-info> is annotated with @ApplicationModule in (package-info.java:0)");
    }

    @Test
    void exposingAnInternalPackageFails() {
        assertStructureViolations(withTestClasses("checkout/internal/package-info.class", "payment/internal/UsesCheckoutType.class"),
                "- Class <example.shop.checkout.internal.package-info> is annotated with @NamedInterface in (package-info.java:0)");
    }

    @Test
    void anApplicationWithoutEventsPasses() {
        var modules = ApplicationModules.of(ShopApplication.class,
                location -> MAIN_ONLY.includes(location) && !location.contains("/example/shop/events/"));
        assertThat(publishedEvents(modules)).isEmpty();

        assertThatCode(() -> verifyStructure(modules)).doesNotThrowAnyException();
    }

    /** The structure check fails with exactly these message lines in any order. */
    private static void assertStructureViolations(ApplicationModules modules, String... lines) {
        assertThatExceptionOfType(Violations.class).isThrownBy(() -> verifyStructure(modules))
                .satisfies(violations -> assertThat(violations.getMessage().lines()).containsExactlyInAnyOrder(lines));
    }

    /** Modulith's verify() plus three rules: only events and value objects among the events, no class in a slice's base package,
     *  and no declaration that opens a slice. */
    private static void verifyStructure(ApplicationModules modules) {
        var onlyEventsAmongTheEvents = classes().that().resideInAPackage("example.shop.events..")
                .and().areTopLevelClasses().and().doNotHaveSimpleName("package-info")
                .should().implement(DomainEvent.class).orShould().implement(ValueObject.class)
                .orShould().beAnnotatedWith(org.jmolecules.event.annotation.DomainEvent.class)
                .allowEmptyShould(true);
        var nothingInBasePackages = noClasses().that().doNotHaveSimpleName("package-info")
                .should().resideInAPackage("example.shop.*");
        var nothingOpensASlice = noClasses().that().resideOutsideOfPackage("example.shop.events..")
                .should().beAnnotatedWith(ApplicationModule.class).orShould().beAnnotatedWith(NamedInterface.class);
        modules.verify(VerificationOptions.defaults()
                .andAdditionalVerifications(onlyEventsAmongTheEvents, nothingInBasePackages, nothingOpensASlice));
    }

    private static Stream<String> dependencies(String slice, ApplicationModules modules) {
        return modules.getModuleByName(slice).orElseThrow().getDirectDependencies(modules).uniqueModules()
                .map(module -> module.getIdentifier().toString());
    }

    private static Stream<String> publishedEvents(ApplicationModules modules) {
        return modules.stream().flatMap(module -> module.getPublishedEvents().stream())
                .map(event -> event.getType().getSimpleName());
    }

    /** The application's main classes plus the test-only classes under example/shop/ whose path starts with one of the given ones. */
    private static ApplicationModules withTestClasses(String... paths) {
        return ApplicationModules.of(ShopApplication.class, location -> MAIN_ONLY.includes(location)
                || Stream.of(paths).anyMatch(path -> location.contains("/example/shop/" + path)));
    }
}
