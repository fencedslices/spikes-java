# s12: Only events cross between slices

Run on 2026-12-19 with the layout below. Earlier layouts, run from 2026-12-13 to 2026-12-17, are under "Also tried".

## Question

Between slices only events cross. A slice never calls another slice's code and never reads its tables; it keeps its own copy of the data it needs, filled from the other slice's events. Can Spring Modulith and the Gradle module layout enforce the Java side of that rule, also when two slices listen to each other and when a slice is tested without the others?

Terms. A *slice* is one Spring Modulith application module, such as `checkout`; its *base package* is `example.shop.<slice>`. Its *events module* is the Gradle subproject `<slice>-events`, which holds its events in the package `example.shop.<slice>events`; Modulith sees that package as a module named `<slice>events`. A hyphen is allowed in a Gradle module name, not in a Java package name. The *fence* is the Gradle dependency rule: a slice depends on another slice's events module only, so the rest of that slice is not on its compile class path.

## Research it comes from

Blueprint issue: only events cross between slices, 2026-12-13, in the blueprint repository (private for now).

## Result

**Works, with nothing declared.** Each slice keeps its events in a package beside its own: `example.shop.checkoutevents` next to `example.shop.checkout`. Modulith sees each events package as an ordinary top-level module, whose base package is exposed. A slice then depends on the other slice's events module and not on the slice, so Modulith's `verify()` finds no cycle, and it shows whose events a slice uses. The cycle check covers the events modules too. Three ArchUnit rules, run by `verify()`, keep everything but events out of the events packages, keep each slice's base package empty, and refuse any declaration that would expose a slice.

**Price.** The rules recognise an events package by its name, `example.shop.*events`. So no slice name may end in "events"; such a slice fails the structure test (test 13).

## Layout

| Subproject | Holds | Depends on |
|---|---|---|
| `checkout-events` | `example.shop.checkoutevents.OrderPlaced` | jMolecules |
| `payment-events` | `example.shop.paymentevents.PaymentFailed` | jMolecules |
| `checkout` | in `example.shop.checkout.internal`: `Checkout` publishes `OrderPlaced`, `PaymentFailedListener` listens to `PaymentFailed`, `Order` is a plain type | `checkout-events`, `payment-events` |
| `payment` | in `example.shop.payment.internal`: `PaymentListener` listens to `OrderPlaced` and publishes `PaymentFailed` | `payment-events`, `checkout-events` |
| `app` | `ShopApplication` and the tests across slices | `checkout`, `payment` |

The events get Gradle modules of their own because, if they lived in the slice modules, `checkout` and `payment` would depend on each other, which Gradle refuses as a circle, and each would see the other's internal code when compiling.

The test-only classes under `app/src/test/java/example/shop/` are left out of the structure check unless a test names them.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The repository's JDK |
| Spring Boot | 4.2.0 | Latest release on Maven Central on 2026-12-13 |
| Spring Modulith | 2.2.0 | Latest release on Maven Central on 2026-12-13 |
| ArchUnit | 1.5.1 | The version Spring Modulith 2.2.0 brings |
| jMolecules | 2.0.1 | The version Spring Modulith 2.2.0 names as its optional dependency; neither BOM manages it |
| PostgreSQL | 18 (`postgres:18-alpine`) | The image S4 uses |

## Results

Run with `./gradlew --project-dir s12-only-events-cross check`. It needs Docker. All 16 tests pass. The structure tests are in `OnlyEventsCrossTest`; each failing case compares all lines of the message.

| # | Observed | Test |
|---|---|---|
| 1 | Two slices that listen to each other pass. The test first asserts that both depend on `checkoutevents` and `paymentevents`, and that Modulith finds both published events. | `slicesThatListenToEachOtherPass` |
| 2 | Injecting another slice's bean fails. | `injectingABeanFromCheckoutsInternalsFails` |
| 3 | Using another slice's type fails. | `usingATypeFromCheckoutsInternalsFails` |
| 4 | A class in an events package that is not an event fails. | `aClassAmongTheEventsThatIsNotAnEventFails` |
| 5 | A class directly in a slice's base package fails. | `aClassInASlicesBasePackageFails` |
| 6 | An annotated event, its nested type, a `ValueObject`, and a `package-info` in an events package and in a base package pass. | `anAnnotatedEventWithANestedTypeAValueObjectAndAPackageInfoPass` |
| 7 | An application without events passes; the test first asserts that Modulith still finds `checkout` and `payment`. | `anApplicationWithoutEventsPasses` |
| 8 | Payment compiles against `OrderPlaced` but not against checkout's internals, and checkout against `PaymentFailed` but not against payment's. | `PaymentCompileFenceTest`, `CheckoutCompileFenceTest` |
| 9 | In the running application, an order makes both events arrive, and both publications end completed. | `EventFlowTest` |
| 10 | Payment tested alone, without `app` and without checkout, passes Modulith's `verify()` and answers `OrderPlaced` with `PaymentFailed`. | `PaymentModuleTest` |
| 11 | Declaring a slice open fails. | `openingASliceFails` |
| 12 | Declaring an internal package a named interface fails. | `exposingAnInternalPackageFails` |
| 13 | A slice whose name ends in "events" fails. | `aSliceWhoseNameEndsInEventsFails` |
| 14 | Two events modules that use each other fail Modulith's cycle check. | `twoEventsModulesThatUseEachOtherFail` |
| 15 | A class in a slice's internal package, exposed through an own annotation that carries `@NamedInterface`, fails. | `exposingAClassThroughAnAnnotationThatCarriesNamedInterfaceFails` |

The messages, the first line each, from 2, 3, 4, 5, 8, 11, 12, 13, 14 and 15:

```
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Checkout within module 'checkout'!
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!
- Class <example.shop.checkoutevents.NotAnEvent> does not implement org.jmolecules.ddd.types.ValueObject in (NotAnEvent.java:0) and Class <example.shop.checkoutevents.NotAnEvent> does not implement org.jmolecules.event.types.DomainEvent in (NotAnEvent.java:0) and Class <example.shop.checkoutevents.NotAnEvent> is not annotated with @DomainEvent in (NotAnEvent.java:0)
- Class <example.shop.checkout.InBasePackage> does reside in a package 'example.shop.*' in (InBasePackage.java:0)
package example.shop.checkout.internal does not exist
- Class <example.shop.checkout.package-info> is meta-annotated with @ApplicationModule in (package-info.java:0)
- Class <example.shop.checkout.internal.package-info> is meta-annotated with @NamedInterface in (package-info.java:0)
- Class <example.shop.newsevents.internal.News> does not implement org.jmolecules.ddd.types.ValueObject in (News.java:0) and Class <example.shop.newsevents.internal.News> does not implement org.jmolecules.event.types.DomainEvent in (News.java:0) and Class <example.shop.newsevents.internal.News> is not annotated with @DomainEvent in (News.java:0)
- Cycle detected: Slice checkoutevents -> Slice paymentevents -> Slice checkoutevents
- Class <example.shop.checkout.internal.Leak> is meta-annotated with @NamedInterface in (Leak.java:0)
```

**The three rules** are in `verifyStructure` and in the structure test below.

- *Only events in `example.shop.*events..`.* Every top-level class implements jMolecules' `DomainEvent` or `ValueObject`, or carries the `@DomainEvent` annotation. `ValueObject` is for top-level helper types of an event. The interfaces are the recommendation: jsonschema2pojo can set them with its schema keyword `javaInterfaces`, while an annotation needs an own annotator class (reading, `jsonschema2pojo-core` 1.3.3 with `javap`, 2026-12-16). The rule also covers sub-packages, so a slice named `newsevents` fails as soon as it has code (test 13).
- *No class directly in `example.shop.*`, except in the events packages.* In ArchUnit, `*` stands for exactly one package level, so this covers the base package of every slice, also a new one. Modulith exposes a base package to all other slices; with this rule nothing in a slice is exposed by default.
- *No `@ApplicationModule` and no `@NamedInterface` anywhere, also not through an own annotation that carries one.* Either one would expose a slice's internals. Modulith also finds them as meta-annotations, so the rule uses ArchUnit's `beMetaAnnotatedWith`, which covers a direct annotation too; with `beAnnotatedWith`, test 15 passes the check (manual try, 2026-12-19). In tests 11, 12 and 15 payment also uses the exposed class, and Modulith itself reports nothing: this rule's line is the only one. The layout needs no declaration, so the rule has no exception.

**Each part is needed** (manual tries, 2026-12-19, each in a copy): without the `ValueObject` alternative of the first rule, test 6 fails on the helper type `CancelledBy`; without the `@DomainEvent` annotation alternative, test 6 fails on the annotated event `OrderCancelled`; with `beAnnotatedWith` instead of `beMetaAnnotatedWith` in the third rule, test 15 raises no violation at all; without `areTopLevelClasses()` test 6 fails on the nested enum `OrderCancelled$Reason`; without the `package-info` exception of the first rule, test 6 fails on `example.shop.checkoutevents.package-info`; without that of the second rule, tests 6 and 11 fail on the base package's `package-info`; without the events packages' exception of the second rule, every structure test fails, starting with `Class <example.shop.checkoutevents.OrderPlaced> does reside in a package 'example.shop.*'`; without `allowEmptyShould(true)` the application without events fails with "failed to check any classes".

**An event cannot carry a slice's internals** (manual try, 2026-12-19): an event in `checkoutevents` with a field of type `Order` failed with `Cycle detected: Slice checkout -> Slice checkoutevents -> Slice checkout` and `Module 'checkoutevents' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!`. In the events module it would not compile either, because `checkout-events` does not depend on `checkout`.

**The running application** uses PostgreSQL from Testcontainers and Modulith's JDBC event registry. The registry holds one publication per event and listener and completes it after the listener has returned, so `EventFlowTest` reads both listeners and both statuses from `event_publication`. When checkout's listener throws, the same test fails, with that publication `FAILED` (manual try, 2026-12-17). The registry creates its own table here (`spring.modulith.events.jdbc.schema-initialization.enabled=true`), which is fine for a spike; an application with Flyway creates it in a migration, as in [S4](../s4-event-classes/).

**A slice tested alone** uses `@ApplicationModuleTest` in payment's own Gradle module, with a test-only `@SpringBootApplication` in `example.shop`, as in [S7](../s7-slice-tests/). `@ApplicationModuleTest` runs Modulith's `verify()` before it starts the slice (its attribute `verifyAutomatically` is `true` by default; reading, `spring-modulith-test` 2.2.0 with `javap`, 2026-12-17). The listener needs a transaction; H2 in memory provides it, because payment has no tables here.

That `verify()` is Modulith's own, without the three rules. A class in `paymentevents` that is not an event, used by payment, leaves `PaymentModuleTest` green; the structure test in `app` fails on it with `- Class <example.shop.paymentevents.PaymentGateway> does not implement org.jmolecules.ddd.types.ValueObject ...` (manual try, 2026-12-19).

**The fence and `verify()` guard different things.** The fence holds only while no one adds `project(":checkout")` to payment's build; with that line, `PaymentCompileFenceTest` fails (manual try, 2026-12-17). `verify()` holds whatever the build says: the test-only classes of tests 2 and 3 compile in `app`, which sees all of checkout. Two events modules whose builds depend on each other fail in Gradle: `Circular dependency between the following tasks: :checkout-events:compileJava ... :payment-events:compileJava` (manual try, 2026-12-19).

Own code: nothing per slice, and once for the application the three rules and the call to `verify()`, 11 lines in `verifyStructure` without its signature and imports.

## Also tried

Manual tries on 2026-12-17, each in a copy of this spike with both slices listening to each other and a plain `verify()`, unless the row says otherwise:

| Variant | Outcome |
|---|---|
| Events in each slice's base package (`example.shop.checkout.OrderPlaced`), the layout of 2026-12-16 | `Cycle detected: Slice checkout -> Slice payment -> Slice checkout`. It passed on 2026-12-16 because only payment listened. |
| `example.shop.events.<slice>` without a declaration | `Module 'payment' depends on non-exposed type example.shop.events.checkout.OrderPlaced within module 'events'!` |
| The same, with `@Modulithic(additionalPackages = "example.shop.events")` on the application class | The same message |
| `@ApplicationModule` without `OPEN` on each `example.shop.events.<slice>` | `Invalid sub-module reference from module 'payment' to module 'events.checkout' (via e.s.p.internal.PaymentListener -> e.s.e.c.OrderPlaced)!` |
| `@ApplicationModule(type = OPEN)` once on `example.shop.events`, in `app` | `verify()` passes for the whole application. Payment tested alone fails, because the declaration is not on its class path: `Module 'payment' depends on non-exposed type example.shop.events.checkout.OrderPlaced within module 'events'!` |
| The same single declaration in a small Gradle module that both events modules depend on | Payment tested alone passes. Not chosen: a slice must take that module along when it moves, and Modulith sees one module `events`, so it shows that a slice uses events but not whose. |
| `@ApplicationModule(type = OPEN)` on each `example.shop.events.<slice>`, in its own Gradle module (an earlier layout of this spike, with the same tests in CI) | Works, and Modulith shows whose events a slice uses. Not chosen: it costs one `package-info.java` per slice that publishes, and a forgotten one fails with `Module 'payment' depends on non-exposed type example.shop.events.payment.PaymentFailed within module 'events'!`. `OPEN` also switches checks off: in Modulith 2.2.0 a use of an open module is not checked for exposure or nesting, and an open module is left out of the cycle check (reading, `ApplicationModule$QualifiedDependency` and `ApplicationModulesSliceAssignment` with `javap`). |

On 2026-12-13, before these layouts: events in `example.shop.checkout.events` as a named interface, with `allowedDependencies` declared per slice. It worked, but a slice that declared nothing was not restricted, so it needed an own check that every slice declares its dependencies.

## Not proven here

- HTTP calls to another slice and SQL on another slice's tables. To Modulith and ArchUnit both are only strings: review.
- That a class sits with the right publisher: an event of checkout in `paymentevents`, or in an events package that names no slice, such as `example.shop.ordersevents` without a slice `orders`, passes. Nor that a `ValueObject` really is an event's helper type. All three: review.
- The three rules in a slice tested alone; they run only in `app` (see above).
- Generated event classes with these rules. [S4](../s4-event-classes/) now generates events that implement `DomainEvent` and helper types that implement `ValueObject`, through jsonschema2pojo's `javaInterfaces` (reading, its schemas, 2026-12-19), but these rules were not run on them.
- Classes in the application's root package `example.shop`, which belong to no slice.
- Checkout tested alone; only payment is. Nor that a slice works after a move into another application; payment alone shows only that its own class path is enough.
- Failed listeners and resubmission: [S9](../s9-event-resubmission/).

## Recommendation

Use this layout: events in `example.shop.<slice>events` in a Gradle module `<slice>-events`, the structure test below, and builds that depend on other slices' events modules only. Nothing is declared, so nothing has to move with a slice but its own modules, and Modulith checks the events modules like any other, cycles included. The price is the naming rule: no slice name ends in "events".

### Text for the blueprint's RULES.md

> **1. Events live with their publisher, beside the slice. Nothing in a slice is exposed.** The events of `checkout` are in `<root>.checkoutevents`, in checkout's Gradle module `checkout-events`. That package holds only events and their helper types. No class sits directly in `<root>.checkout`; the code is in packages below it. No slice name ends in "events". Nothing declares `@ApplicationModule` or `@NamedInterface`.
>
> **2. Slices exchange only events.** A slice never calls another slice's code or reads its tables. It keeps its own copy of the data it needs, filled from the other slice's events. Two slices may listen to each other.
>
> How they are checked:
> - The structure test runs Spring Modulith's `verify()` with three ArchUnit rules. It fails on any use of another slice's types or beans, on a cycle, also between events packages, on a class under `<root>.*events` that is neither an event (`DomainEvent`) nor a helper type (`ValueObject`), on a class directly in a slice's base package, and on `@ApplicationModule` or `@NamedInterface`, also as a meta-annotation.
> - The structure test runs in the application module, across all slices. A slice tested alone with `@ApplicationModuleTest` runs only Modulith's own `verify()`, without the three rules. A small shared test library that holds the rules could close this; it is not built here.
> - A slice's build depends only on the events modules of other slices, so the compiler rejects the rest.
> - Code review checks HTTP calls to another slice, SQL on another slice's tables, that an event is in its publisher's package, and that a `ValueObject` is an event's helper type.

### The structure test for the blueprint

```java
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import org.jmolecules.ddd.types.ValueObject;
import org.jmolecules.event.types.DomainEvent;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.ApplicationModule;
import org.springframework.modulith.NamedInterface;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.VerificationOptions;

class ModularityTest {

    @Test
    void slicesExchangeOnlyEvents() {
        var onlyEventsInEventsPackages = classes().that().resideInAPackage("example.shop.*events..")
                .and().areTopLevelClasses().and().doNotHaveSimpleName("package-info")
                .should().implement(DomainEvent.class).orShould().implement(ValueObject.class)
                .orShould().beAnnotatedWith(org.jmolecules.event.annotation.DomainEvent.class)
                .allowEmptyShould(true);
        var nothingInBasePackages = noClasses().that().doNotHaveSimpleName("package-info")
                .and().resideOutsideOfPackage("example.shop.*events").should().resideInAPackage("example.shop.*");
        var noDeclarations = noClasses().should().beMetaAnnotatedWith(ApplicationModule.class)
                .orShould().beMetaAnnotatedWith(NamedInterface.class);
        var modules = ApplicationModules.of(ShopApplication.class);
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .contains("checkout", "payment");
        modules.verify(VerificationOptions.defaults()
                .andAdditionalVerifications(onlyEventsInEventsPackages, nothingInBasePackages, noDeclarations));
    }
}
```

It lives in `app` and needs `spring-modulith-starter-test` and the two jMolecules libraries. The names `checkout` and `payment` stand for the application's own slices; the assertion keeps the test from passing when Modulith finds no slice at all. It ran as printed, with a package line, in a copy of this spike (manual try, 2026-12-19); CI runs the same rules in `verifyStructure`.
