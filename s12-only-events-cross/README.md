# s12: Only events cross between slices

Run on 2026-12-17 with the layout below. Earlier layouts, run on 2026-12-13 and 2026-12-16, are under "Also tried".

## Question

Between slices only events cross. A slice never calls another slice's code and never reads its tables; it keeps its own copy of the data it needs, filled from the other slice's events. Can Spring Modulith and the Gradle module layout enforce the Java side of that rule, also when two slices listen to each other and when a slice is tested without the others?

Terms. A *slice* is one Spring Modulith application module, such as `checkout`; its *base package* is `example.shop.<slice>`. Its *API module* is the Gradle subproject `<slice>-api`, which holds its events. The *fence* is the Gradle dependency rule: a slice depends on another slice's API module only, so the rest of that slice is not on its compile class path.

## Research it comes from

Blueprint issue: only events cross between slices, 2026-12-13, in the blueprint repository (private for now).

## Result

**Works, with one declaration per slice that publishes events.** Each slice keeps its events in a package beside its own: `example.shop.events.checkout` next to `example.shop.checkout`. A slice then depends on the other slice's events and not on the slice, so Modulith's `verify()` finds no cycle, and Modulith shows whose events a slice uses. Each events package is declared an open module, in the slice's API module, so the declaration moves with the slice. Three ArchUnit rules, run by `verify()`, keep everything but events out of `example.shop.events`, keep each slice's base package empty, and refuse any declaration that would open a slice.

## Layout

| Subproject | Holds | Depends on |
|---|---|---|
| `checkout-api` | `example.shop.events.checkout`: `OrderPlaced` and the declaration | jMolecules, `spring-modulith-api` |
| `payment-api` | `example.shop.events.payment`: `PaymentFailed` and the declaration | jMolecules, `spring-modulith-api` |
| `checkout` | in `example.shop.checkout.internal`: `Checkout` publishes `OrderPlaced`, `PaymentFailedListener` listens to `PaymentFailed`, `Order` is a plain type | `checkout-api`, `payment-api` |
| `payment` | in `example.shop.payment.internal`: `PaymentListener` listens to `OrderPlaced` and publishes `PaymentFailed` | `payment-api`, `checkout-api` |
| `app` | `ShopApplication` and the tests across slices | `checkout`, `payment` |

The declaration, in `checkout-api` as `package-info.java`:

```java
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package example.shop.events.checkout;
```

Modulith treats `example.shop.events` as a module of its own and `events.checkout` as a module nested in it. Without `OPEN`, other slices may not use a nested module ("Also tried"). The declaration is the price of these nested names; with `example.shop.checkoutevents` none is needed ("Also tried").

**What `OPEN` switches off.** In Modulith 2.2.0, a use of an open module is not checked for exposure or nesting, and an open module is left out of the cycle check (reading, `ApplicationModule$QualifiedDependency` and `ApplicationModulesSliceAssignment` in `spring-modulith-core` with `javap`, 2026-12-17). For a package that holds only public events, that hides one thing: two events packages that use each other. Gradle refuses that, because each is in its own API module (manual try, 2026-12-17, both API modules depending on each other: `Circular dependency between the following tasks: :checkout-api:compileJava ... :payment-api:compileJava`).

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

Run with `./gradlew --project-dir s12-only-events-cross check`. It needs Docker. All 13 tests pass. The structure tests are in `OnlyEventsCrossTest`; each failing case compares all lines of the message.

| # | Observed | Test |
|---|---|---|
| 1 | Two slices that listen to each other pass. The test first asserts that both depend on `events.checkout` and `events.payment`, and that Modulith finds both published events. | `slicesThatListenToEachOtherPass` |
| 2 | Injecting another slice's bean fails. | `injectingABeanFromCheckoutsInternalsFails` |
| 3 | Using another slice's type fails. | `usingATypeFromCheckoutsInternalsFails` |
| 4 | A class among the events that is not an event fails. | `aClassAmongTheEventsThatIsNotAnEventFails` |
| 5 | A class directly in a slice's base package fails. | `aClassInASlicesBasePackageFails` |
| 6 | An annotated event, its nested type, a `ValueObject`, and a `package-info` in a base package pass. | `anAnnotatedEventWithANestedTypeAValueObjectAndAPackageInfoPass` |
| 7 | An application without events passes. | `anApplicationWithoutEventsPasses` |
| 8 | Payment compiles against `OrderPlaced` but not against checkout's internals, and checkout against `PaymentFailed` but not against payment's. | `PaymentCompileFenceTest`, `CheckoutCompileFenceTest` |
| 9 | In the running application, an order makes both events arrive, and both publications end completed. | `EventFlowTest` |
| 10 | Payment tested alone, without `app` and without checkout, passes Modulith's `verify()` and answers `OrderPlaced` with `PaymentFailed`. | `PaymentModuleTest` |
| 11 | Declaring a slice open fails. | `openingASliceFails` |
| 12 | Declaring an internal package a named interface fails. | `exposingAnInternalPackageFails` |

The messages, one line each from 2, 3, 4, 5, 8, 11 and 12:

```
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Checkout within module 'checkout'!
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!
- Class <example.shop.events.checkout.NotAnEvent> does not implement org.jmolecules.ddd.types.ValueObject in (NotAnEvent.java:0) and Class <example.shop.events.checkout.NotAnEvent> does not implement org.jmolecules.event.types.DomainEvent in (NotAnEvent.java:0) and Class <example.shop.events.checkout.NotAnEvent> is not annotated with @DomainEvent in (NotAnEvent.java:0)
- Class <example.shop.checkout.InBasePackage> does reside in a package 'example.shop.*' in (InBasePackage.java:0)
package example.shop.checkout.internal does not exist
- Class <example.shop.checkout.package-info> is annotated with @ApplicationModule in (package-info.java:0)
- Class <example.shop.checkout.internal.package-info> is annotated with @NamedInterface in (package-info.java:0)
```

**The three rules** are in `verifyStructure` and in the structure test below.

- *Only events in `example.shop.events..`.* Every top-level class implements jMolecules' `DomainEvent` or `ValueObject`, or carries the `@DomainEvent` annotation. `ValueObject` is for top-level helper types of an event. The interfaces are the recommendation: jsonschema2pojo can set them with its schema keyword `javaInterfaces`, while an annotation needs an own annotator class (reading, `jsonschema2pojo-core` 1.3.3 with `javap`, 2026-12-16).
- *No class in `example.shop.*`.* In ArchUnit, `*` stands for exactly one package level, so this covers the base package of every slice, also a new one. Modulith exposes a base package to all other slices; with this rule nothing in a slice is exposed by default. It also rejects an event directly in `example.shop.events`, which would belong to no slice (manual try, 2026-12-17: `Class <example.shop.events.Stray> does reside in a package 'example.shop.*'`).
- *No `@ApplicationModule` and no `@NamedInterface` outside `example.shop.events..`.* Either one would open a slice's internals. In tests 11 and 12 payment also uses checkout's `Order`, and Modulith itself reports nothing: this rule's line is the only one. The rule also forbids a slice to declare modules of its own inside it.

**Each part is needed** (manual tries, 2026-12-17, in a copy): without `areTopLevelClasses()` test 6 fails on the nested enum; without the `package-info` exception of the first rule every structure test that imports a declaration fails on it, and without that of the second rule test 6 fails; without `allowEmptyShould(true)` the application without events fails with "failed to check any classes".

**An event cannot carry a slice's internals** (manual try, 2026-12-17): an event with a field of type `Order` failed with `Module 'events.checkout' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!`. In the API module it would not compile either, because `checkout-api` does not depend on `checkout`.

**The running application** uses PostgreSQL from Testcontainers and Modulith's JDBC event registry. The registry holds one publication per event and listener and completes it after the listener has returned, so `EventFlowTest` reads both listeners and both statuses from `event_publication`. When checkout's listener throws, the same test fails, with that publication `FAILED` (manual try, 2026-12-17). The registry creates its own table here (`spring.modulith.events.jdbc.schema-initialization.enabled=true`), which is fine for a spike; an application with Flyway creates it in a migration, as in [S4](../s4-event-classes/).

**A slice tested alone** uses `@ApplicationModuleTest` in payment's own Gradle module, with a test-only `@SpringBootApplication` in `example.shop`, as in [S7](../s7-slice-tests/). `@ApplicationModuleTest` runs `verify()` before it starts the slice (its attribute `verifyAutomatically` is `true` by default; reading, `spring-modulith-test` 2.2.0 with `javap`, 2026-12-17), so every declaration that payment needs must be on payment's class path. The listener needs a transaction; H2 in memory provides it, because payment has no tables here.

**A forgotten declaration fails** (manual try, 2026-12-17): without the one in `payment-api`, `PaymentModuleTest` fails with `Module 'payment' depends on non-exposed type example.shop.events.payment.PaymentFailed within module 'events'!`.

**The fence and `verify()` guard different things.** The fence holds only while no one adds `project(":checkout")` to payment's build; with that line, `PaymentCompileFenceTest` fails (manual try, 2026-12-17). `verify()` holds whatever the build says: the test-only classes of tests 2 and 3 compile in `app`, which sees all of checkout.

Own lines, with imports and blank lines: 5 for each publishing slice's declaration, 13 once for the three rules and the call to `verify()`.

## Also tried

Manual tries on 2026-12-17, each in a copy of this spike with both slices listening to each other and a plain `verify()`:

| Variant | Outcome |
|---|---|
| Events in each slice's base package (`example.shop.checkout.OrderPlaced`), the layout of 2026-12-16 | `Cycle detected: Slice checkout -> Slice payment -> Slice checkout`. It passed on 2026-12-16 because only payment listened. |
| `example.shop.events.<slice>` without a declaration | `Module 'payment' depends on non-exposed type example.shop.events.checkout.OrderPlaced within module 'events'!` |
| The same, with `@Modulithic(additionalPackages = "example.shop.events")` on the application class | The same message |
| `@ApplicationModule(type = OPEN)` once on `example.shop.events`, in `app` | `verify()` passes for the whole application. **Payment tested alone fails**, because the declaration is not on its class path: `Module 'payment' depends on non-exposed type example.shop.events.checkout.OrderPlaced within module 'events'!` |
| The same single declaration in a small Gradle module that both API modules depend on | Payment tested alone passes. Not chosen: it is one more module, which a slice must take along when it moves, and Modulith sees one module `events`, so it shows that a slice uses events but not whose. |
| `@ApplicationModule` without `OPEN` on each `example.shop.events.<slice>`, none on `events` | `Invalid sub-module reference from module 'payment' to module 'events.checkout' (via e.s.p.internal.PaymentListener -> e.s.e.c.OrderPlaced)!` |

One more layout works and needs no declaration: events in `example.shop.checkoutevents` and `example.shop.paymentevents`. Each is an ordinary top-level module with an exposed base package, so nothing is opened and the cycle check covers it. The structure tests, adapted to these names, and `PaymentModuleTest` pass, and Modulith shows whose events a slice uses: `payment` depends on `checkoutevents` and `paymentevents` (manual try, 2026-12-17). Its price: the rules match `example.shop.*events`, so no slice name may end in "events".

On 2026-12-13, before these layouts: events in `example.shop.checkout.events` as a named interface, with `allowedDependencies` declared per slice. It worked, but a slice that declared nothing was not restricted, so it needed an own check that every slice declares its dependencies.

## Not proven here

- HTTP calls to another slice and SQL on another slice's tables. To Modulith and ArchUnit both are only strings: review.
- That a class sits with the right publisher: an event of checkout in `example.shop.events.payment`, or in a package that names no slice, passes. Nor that a `ValueObject` really is an event's helper type. Both: review.
- Generated event classes with these rules. S4 generates events, but without the jMolecules interfaces.
- Classes in the application's root package `example.shop`, which belong to no slice.
- Checkout tested alone; only payment is. Nor that a slice works after a move into another application; payment alone shows only that its own class path is enough.
- Failed listeners and resubmission: [S9](../s9-event-resubmission/).

## Recommendation

Use this layout: events in `example.shop.events.<slice>` in the slice's API module, the declaration next to them, the structure test below, and builds that depend on other slices' API modules only. The declaration belongs to the publisher, so a slice takes it along when it moves, and its tests run without the rest of the application. The price of the nested names is one `package-info.java` per slice that publishes; a forgotten one fails the build. The names `example.shop.<slice>events` avoid that price, in exchange for a naming restriction ("Also tried").

### Text for the blueprint's RULES.md

> **1. Events live with their publisher, beside the slice. Everything in a slice is private.** The events of `checkout` are in `<root>.events.checkout`, in checkout's API module. That package holds only events and their helper types, and its `package-info.java` declares `@ApplicationModule(type = OPEN)`. No class sits directly in `<root>.checkout`; the code is in packages below it.
>
> **2. Slices exchange only events.** A slice never calls another slice's code or reads its tables. It keeps its own copy of the data it needs, filled from the other slice's events. Two slices may listen to each other.
>
> How they are checked:
> - The structure test runs Spring Modulith's `verify()` with three ArchUnit rules. It fails on any use of another slice's types or beans, on a class under `<root>.events` that is neither an event (`DomainEvent`) nor a helper type (`ValueObject`), on a class directly in a slice's base package, and on `@ApplicationModule` or `@NamedInterface` outside `<root>.events`.
> - A slice's build depends only on the API modules of other slices, so the compiler rejects the rest.
> - Code review checks HTTP calls to another slice, SQL on another slice's tables, that an event is in its publisher's package, and that a `ValueObject` is an event's helper type.

### The structure test for the blueprint

```java
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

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
        var onlyEventsAmongTheEvents = classes().that().resideInAPackage("example.shop.events..")
                .and().areTopLevelClasses().and().doNotHaveSimpleName("package-info")
                .should().implement(DomainEvent.class).orShould().implement(ValueObject.class)
                .orShould().beAnnotatedWith(org.jmolecules.event.annotation.DomainEvent.class)
                .allowEmptyShould(true);
        var nothingInBasePackages = noClasses().that().doNotHaveSimpleName("package-info")
                .should().resideInAPackage("example.shop.*");
        var nothingOpensASlice = noClasses().that().resideOutsideOfPackage("example.shop.events..")
                .should().beAnnotatedWith(ApplicationModule.class).orShould().beAnnotatedWith(NamedInterface.class);
        ApplicationModules.of(ShopApplication.class).verify(VerificationOptions.defaults()
                .andAdditionalVerifications(onlyEventsAmongTheEvents, nothingInBasePackages, nothingOpensASlice));
    }
}
```

It lives in `app` and needs `spring-modulith-starter-test` and the two jMolecules libraries. It ran as printed, with a package line, in a copy of this spike (manual try, 2026-12-17); CI runs the same rules in `verifyStructure`.
