package example.shop;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.regex.Pattern;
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
 * Each slice's events live in example.shop.<slice>events, and nothing in example.shop.<slice> is exposed. The
 * test-only classes under example/shop/ are left out unless a test imports them on purpose.
 */
class OnlyEventsCrossTest {

    private static final ImportOption MAIN_ONLY = new ImportOption.DoNotIncludeTests();

    @Test
    void slicesThatListenToEachOtherPass() {
        var modules = ApplicationModules.of(ShopApplication.class);
        assertThat(dependencies("checkout", modules)).containsExactlyInAnyOrder("checkoutevents", "paymentevents");
        assertThat(dependencies("payment", modules)).containsExactlyInAnyOrder("paymentevents", "checkoutevents");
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
        assertStructureViolations(withTestClasses("checkoutevents/NotAnEvent.class"),
                "- Class <example.shop.checkoutevents.NotAnEvent> does not implement org.jmolecules.ddd.types.ValueObject in (NotAnEvent.java:0)"
                        + " and Class <example.shop.checkoutevents.NotAnEvent> does not implement org.jmolecules.event.types.DomainEvent in (NotAnEvent.java:0)"
                        + " and Class <example.shop.checkoutevents.NotAnEvent> is not annotated with @DomainEvent in (NotAnEvent.java:0)");
    }

    @Test
    void aClassInASlicesBasePackageFails() {
        assertStructureViolations(withTestClasses("checkout/InBasePackage.class"),
                "- Class <example.shop.checkout.InBasePackage> does reside in a package 'example.shop.*' in (InBasePackage.java:0)");
    }

    @Test
    void anAnnotatedEventWithANestedTypeAValueObjectAndAPackageInfoPass() {
        var modules = withTestClasses("checkoutevents/OrderCancelled", "checkoutevents/CancelledBy.class",
                "checkoutevents/package-info.class", "payment/package-info.class");
        assertThat(publishedEvents(modules)).containsExactlyInAnyOrder("OrderPlaced", "OrderCancelled", "PaymentFailed");

        assertThatCode(() -> verifyStructure(modules)).doesNotThrowAnyException();
    }

    @Test
    void openingASliceFails() {
        assertStructureViolations(withTestClasses("checkout/package-info.class", "payment/internal/UsesCheckoutType.class"),
                "- Class <example.shop.checkout.package-info> is meta-annotated with @ApplicationModule in (package-info.java:0)");
    }

    @Test
    void exposingAnInternalPackageFails() {
        assertStructureViolations(withTestClasses("checkout/internal/package-info.class", "payment/internal/UsesCheckoutType.class"),
                "- Class <example.shop.checkout.internal.package-info> is meta-annotated with @NamedInterface in (package-info.java:0)");
    }

    @Test
    void exposingAClassThroughAnAnnotationThatCarriesNamedInterfaceFails() {
        assertStructureViolations(withTestClasses("checkout/internal/Leak.class", "payment/internal/UsesLeak.class"),
                "- Class <example.shop.checkout.internal.Leak> is meta-annotated with @NamedInterface in (Leak.java:0)");
    }

    @Test
    void aSliceWhoseNameEndsInEventsFails() {
        assertStructureViolations(withTestClasses("newsevents/internal/News.class"),
                "- Class <example.shop.newsevents.internal.News> does not implement org.jmolecules.ddd.types.ValueObject in (News.java:0)"
                        + " and Class <example.shop.newsevents.internal.News> does not implement org.jmolecules.event.types.DomainEvent in (News.java:0)"
                        + " and Class <example.shop.newsevents.internal.News> is not annotated with @DomainEvent in (News.java:0)");
    }

    @Test
    void twoEventsModulesThatUseEachOtherFail() {
        assertStructureViolations(withTestClasses("checkoutevents/OrderOnHold.class", "paymentevents/PaymentRetried.class"),
                "- Cycle detected: Slice checkoutevents -> ",
                "                Slice paymentevents -> ",
                "                Slice checkoutevents",
                "  1. Dependencies of Slice checkoutevents",
                "    - Constructor <example.shop.checkoutevents.OrderOnHold.<init>(example.shop.paymentevents.PaymentFailed)>"
                        + " has parameter of type <example.shop.paymentevents.PaymentFailed> in (OrderOnHold.java:0)",
                "    - Field <example.shop.checkoutevents.OrderOnHold.cause> has type <example.shop.paymentevents.PaymentFailed> in (OrderOnHold.java:0)",
                "    - Method <example.shop.checkoutevents.OrderOnHold.cause()> has return type <example.shop.paymentevents.PaymentFailed> in (OrderOnHold.java:0)",
                "  2. Dependencies of Slice paymentevents",
                "    - Constructor <example.shop.paymentevents.PaymentRetried.<init>(example.shop.checkoutevents.OrderOnHold)>"
                        + " has parameter of type <example.shop.checkoutevents.OrderOnHold> in (PaymentRetried.java:0)",
                "    - Field <example.shop.paymentevents.PaymentRetried.hold> has type <example.shop.checkoutevents.OrderOnHold> in (PaymentRetried.java:0)",
                "    - Method <example.shop.paymentevents.PaymentRetried.hold()> has return type <example.shop.checkoutevents.OrderOnHold> in (PaymentRetried.java:0)");
    }

    @Test
    void anApplicationWithoutEventsPasses() {
        var modules = ApplicationModules.of(ShopApplication.class,
                location -> MAIN_ONLY.includes(location) && !location.matches(Pattern.compile(".*/example/shop/\\w+events/.*")));
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder("checkout", "payment");
        assertThat(publishedEvents(modules)).isEmpty();

        assertThatCode(() -> verifyStructure(modules)).doesNotThrowAnyException();
    }

    /** The structure check fails with exactly these message lines in any order. */
    private static void assertStructureViolations(ApplicationModules modules, String... lines) {
        assertThatExceptionOfType(Violations.class).isThrownBy(() -> verifyStructure(modules))
                .satisfies(violations -> assertThat(violations.getMessage().lines()).containsExactlyInAnyOrder(lines));
    }

    /** Modulith's verify() plus three rules: only events and value objects in the events packages, no class in a slice's
     *  base package, and no declaration that would expose a slice. */
    private static void verifyStructure(ApplicationModules modules) {
        var onlyEventsInEventsPackages = classes().that().resideInAPackage("example.shop.*events..")
                .and().areTopLevelClasses().and().doNotHaveSimpleName("package-info")
                .should().implement(DomainEvent.class).orShould().implement(ValueObject.class)
                .orShould().beAnnotatedWith(org.jmolecules.event.annotation.DomainEvent.class)
                .allowEmptyShould(true);
        var nothingInBasePackages = noClasses().that().doNotHaveSimpleName("package-info")
                .and().resideOutsideOfPackage("example.shop.*events").should().resideInAPackage("example.shop.*");
        var noDeclarations = noClasses().should().beMetaAnnotatedWith(ApplicationModule.class)
                .orShould().beMetaAnnotatedWith(NamedInterface.class);
        modules.verify(VerificationOptions.defaults()
                .andAdditionalVerifications(onlyEventsInEventsPackages, nothingInBasePackages, noDeclarations));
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
