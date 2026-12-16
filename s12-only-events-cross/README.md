# s12: Only events cross between slices

Run on 2026-12-13 with declared dependencies (see "Also tried, 2026-12-13"). Run again on 2026-12-16 with the layout below, which needs no declaration at all.

## Question

The rule to check: between slices only events cross. A slice never calls another slice's code, by Java call or by HTTP, and never reads its tables. It keeps its own copy of the data it needs, filled from the other slice's events. Can Spring Modulith and the Gradle module layout enforce the Java side of that rule with the framework's own checks, so that exactly one dependency is allowed: the producer's event types in its API module? And can that work from package names alone, with nothing declared per slice?

Terms. A *slice* is one Spring Modulith application module, such as `checkout`; its *base package* is `example.shop.<slice>`. Its *API module* is the Gradle subproject `<slice>-api`, which holds the events other slices may use. By default Modulith exposes a module's base package only; its sub-packages, such as `example.shop.checkout.internal`, are hidden from other modules.
The *fence* is the Gradle dependency rule: a consumer depends on the producer's API module only, so the rest of the producer is not on its compile class path. Spike [S4](../s4-event-classes/) showed that an API jar and an implementation jar form one Modulith module, and used the same package layout as this spike.

## Research it comes from

Blueprint issue: only events cross between slices, 2026-12-13, in the blueprint repository (private for now).

## Result

**Works, from package names alone.** Rules:

1. A slice's base package holds only its events; everything else lives below it.
2. Slices exchange only events.

With these rules, Modulith's default `verify()` lets payment use checkout's event and rejects any other type of checkout, bean or not. It also rejects a new slice that declares nothing. One ArchUnit rule, run by Modulith with `verify()`, fails the build when a class in a slice's base package is not annotated with jMolecules' `@DomainEvent`. Nothing is declared per slice: no `package-info.java`, no `allowedDependencies`, no `@NamedInterface`. The fence refuses the same use at compile time. HTTP and SQL between slices are not visible to either (point 7).

## Layout

| Subproject | Holds | Depends on |
|---|---|---|
| `checkout-api` | `example.shop.checkout.OrderPlaced`, a record annotated `@DomainEvent`, in checkout's base package | `jmolecules-events` |
| `checkout` | `example.shop.checkout.internal.Checkout` (an empty `@Service`) and `example.shop.checkout.internal.Order` (a record) | `checkout-api`, `spring-context` |
| `payment` | `example.shop.payment.internal.PaymentListener`, an empty `@ApplicationModuleListener` for `OrderPlaced` | `checkout-api`, `spring-modulith-events-api` |
| `app` | `example.shop.ShopApplication`, and `OnlyEventsCrossTest` with its test-only fixtures | all |

The test-only fixtures in `app/src/test/java/example/shop/`:

| Fixture | Breaks the rule by |
|---|---|
| `payment/internal/InjectsCheckoutBean` | injecting `Checkout`, a bean from checkout's internal package |
| `payment/internal/UsesCheckoutType` | taking an `Order`, a type from checkout's internal package |
| `shipping/internal/Shipping` | being a new slice that declares nothing, and taking an `Order` |
| `checkout/NotAnEvent` | being a record directly in checkout's base package that is not annotated `@DomainEvent` |

An event generator writes into the slice's base package, in the API module, and puts `@DomainEvent` on each class it writes. S4 generated its events into the base package already.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The repository's JDK; its `javax.tools` compiler runs the fence test |
| Spring Boot | 4.2.0 | Latest release on Maven Central on 2026-12-13 |
| Spring Modulith | 2.2.0 (BOM) | Latest release on Maven Central on 2026-12-13 |
| ArchUnit | 1.5.1 | The version Spring Modulith 2.2.0 brings |
| jMolecules events | 2.0.1 | The version `spring-modulith-events-api` 2.2.0 names as its optional dependency (reading, its POM); neither BOM manages it |

## Results

Run with:

```
./gradlew --project-dir s12-only-events-cross check
```

All 6 tests pass: `OnlyEventsCrossTest` 5, `PaymentCompileFenceTest` 1. Nothing is `@Disabled`.

Every `OnlyEventsCrossTest` case runs the same structure check, `verifyStructure`: Modulith's `verify()` with one extra ArchUnit rule (point 5). The failing cases compare the message's lines with the expected ones in any order, because a message holds several violations.

**How the fixtures stay in every build.** By default `ApplicationModules.of` leaves test classes out (`ImportOption.DoNotIncludeTests`), so `slicesExchangeOnlyEvents` sees only the real slices. Each failing case passes an `ImportOption` that takes the main classes plus one fixture's class files, so the result is the same in every run.

### 1. The structure check passes when payment uses only checkout's event: works

CI test: `OnlyEventsCrossTest.slicesExchangeOnlyEvents`. It asserts that payment depends on checkout and that checkout exposes `OrderPlaced`, so the check has something to check, then runs the structure check, which passes.

### 2. Injecting a bean from checkout's internals fails: works

CI test: `OnlyEventsCrossTest.injectingABeanFromCheckoutsInternalsFails`, with `payment/internal/InjectsCheckoutBean`. `verify()` throws `org.springframework.modulith.core.Violations` with three violations, one per place the type is used:

```
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Checkout within module 'checkout'!
InjectsCheckoutBean declares constructor InjectsCheckoutBean(Checkout) in (InjectsCheckoutBean.java:0)
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Checkout within module 'checkout'!
Field <example.shop.payment.internal.InjectsCheckoutBean.checkout> has type <example.shop.checkout.internal.Checkout> in (InjectsCheckoutBean.java:0)
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Checkout within module 'checkout'!
Constructor <example.shop.payment.internal.InjectsCheckoutBean.<init>(example.shop.checkout.internal.Checkout)> has parameter of type <example.shop.checkout.internal.Checkout> in (InjectsCheckoutBean.java:0)
```

### 3. Using a type from checkout's internals fails: works

CI test: `OnlyEventsCrossTest.usingATypeFromCheckoutsInternalsFails`, with `payment/internal/UsesCheckoutType`, which is not a bean:

```
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!
Order declares parameter Order.amountOf(Order) in (UsesCheckoutType.java:0)
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!
Method <example.shop.payment.internal.UsesCheckoutType.amountOf(example.shop.checkout.internal.Order)> calls method <example.shop.checkout.internal.Order.totalCents()> in (UsesCheckoutType.java:9)
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!
Method <example.shop.payment.internal.UsesCheckoutType.amountOf(example.shop.checkout.internal.Order)> has parameter of type <example.shop.checkout.internal.Order> in (UsesCheckoutType.java:0)
```

Points 2 and 3 also show that `verify()` does not depend on the fence: the fixtures are compiled in `app`, whose class path has all of checkout, and `verify()` still rejects them.

### 4. A new slice that declares nothing is restricted too: works

CI test: `OnlyEventsCrossTest.aNewSliceThatDeclaresNothingIsRestrictedToo`, with `shipping/internal/Shipping`. The slice has no `package-info.java`; it takes an `Order`. The same three violations as in point 3 name `Module 'shipping'` and `example.shop.shipping.internal.Shipping`. With declared dependencies, a slice that declared nothing passed `verify()` ("Also tried, 2026-12-13").

### 5. A class in a slice's base package that is not an event fails: works

CI test: `OnlyEventsCrossTest.aClassInASlicesBasePackageThatIsNotAnEventFails`, with `checkout/NotAnEvent`, a record in `example.shop.checkout` without `@DomainEvent`:

```
- Class <example.shop.checkout.NotAnEvent> is not annotated with @DomainEvent in (NotAnEvent.java:0)
```

Without this rule, `NotAnEvent` would be exposed to every other slice, since Modulith exposes the base package. The rule is plain ArchUnit, given to Modulith's `verify` (reading, `spring-modulith-core` 2.2.0 with `javap`: `ApplicationModules.verify(VerificationOptions)`, `VerificationOptions.defaults().andAdditionalVerifications(ArchRule...)`; the extra rules are evaluated against the same classes as `verify()`):

```java
var basePackages = modules.stream().map(module -> module.getBasePackage().getName()).toArray(String[]::new);
var onlyEventsInBasePackages = classes().that().resideInAnyPackage(basePackages)
        .should().beAnnotatedWith(DomainEvent.class);
modules.verify(VerificationOptions.defaults().andAdditionalVerifications(onlyEventsInBasePackages));
```

`resideInAnyPackage` with package names without `..` matches those packages only, not their sub-packages. The base packages come from Modulith, so a new slice is covered without a change to the test.

Why `@DomainEvent` (`org.jmolecules.event.annotation.DomainEvent`), weighed against the other ways to tell an event:

| Criterion | Generator can meet it | ArchUnit checks it | Catches a stray record or DTO |
|---|---|---|---|
| Class comes from the `-api` module | yes | only by inspecting each class's source location: own code | yes |
| Class is a record | yes | `beRecords()` | no: a request or view record passes |
| Class carries a marker annotation | yes: one line per class | `beAnnotatedWith(...)` | yes |
| Name in past tense | yes | only a name pattern, and English tense is not a pattern | no |

The marker is the only one that is both checked by ArchUnit as is and explicit. jMolecules is the library Spring Modulith already knows: `spring-modulith-events-api` lists `jmolecules-events` as an optional dependency (reading, its 2.2.0 POM), and `spring-modulith-core` names `org.jmolecules.event.annotation.DomainEvent` as an event marker (reading, the constant `Types.JMoleculesTypes.AT_DOMAIN_EVENT` in the 2.2.0 jar). `jmolecules-events` alone does not switch on Modulith's jMolecules rules: `VerificationOptions.defaults()` adds them only when `org.jmolecules.archunit.JMoleculesDddRules` or `JMoleculesArchitectureRules` is on the class path (reading, `Types.JMoleculesTypes.getRules()` with `javap`; seen in CI: the passing test runs with `jmolecules-events` and no further rule fires). In the public API of `VerificationOptions`, `ApplicationModules` and `ApplicationModule` 2.2.0 there is no switch that limits a base package to some types (reading, `javap`).

Mutation check (**manual try**, 2026-12-16): removing `@DomainEvent` from `OrderPlaced` fails all five tests with `- Class <example.shop.checkout.OrderPlaced> is not annotated with @DomainEvent in (OrderPlaced.java:0)`; restored afterwards.

A `package-info.java` in a base package is a class to ArchUnit, so the rule reports it (**manual try**, 2026-12-16: an annotated `package-info.java` in `example.shop.checkout` gave `- Class <example.shop.checkout.package-info> is not annotated with @DomainEvent in (package-info.java:0)`; removed afterwards). A blueprint that keeps `package-info.java` in base packages, for example for nullness annotations, needs `.and().doNotHaveSimpleName("package-info")` in the rule (not tried).

### 6. The fence refuses checkout's internals in payment: works

CI test: `PaymentCompileFenceTest.checkoutsEventCompilesButCheckoutsBeanDoesNot`, the approach of S4. Gradle passes payment's main compile class path to the test as a system property. The test compiles two one-line classes with the JDK's compiler (`javax.tools.ToolProvider`), in the same JVM. One imports `example.shop.checkout.OrderPlaced` and compiles. The other imports `example.shop.checkout.internal.Checkout` and fails with:

```
package example.shop.checkout.internal does not exist
```

The fence and `verify()` guard different things. The fence holds only as long as no one adds `project(":checkout")` to payment's build; `verify()` holds whatever the build says (points 2 and 3). The fence does not stop a non-event class in `checkout-api`'s base package; point 5 does.

### 7. What `verify()` cannot see: review only for HTTP and SQL

- **An HTTP call to another slice inside the application.** To Modulith and ArchUnit, a `RestClient` call to `/checkout/orders/{id}` is a dependency on `RestClient` and a string; the target slice is not visible. ArchUnit could forbid a slice from using HTTP client types at all (`noClasses().that().resideInAPackage("..payment..").should().dependOnClassesThat().belongToAnyOf(RestClient.class, ...)`), but that also forbids calls to external services, so it does not fit as a general rule.
- **SQL that reads another slice's tables.** A `JdbcClient` or `@Query` string that names checkout's table is a string constant; neither Modulith nor ArchUnit models it. A check would have to come from the database, with one schema and one role per slice and grants. That is not a Spring or ArchUnit check and was not tried here.

Reading, 2026-12-13: the Spring Modulith verification page lists three rules (no cycles; access to other modules through API packages only; explicitly allowed dependencies only), plus jMolecules rules when that library is present. Neither that page nor the fundamentals page mentions HTTP, SQL, JDBC or tables (https://docs.spring.io/spring-modulith/reference/verification.html, https://docs.spring.io/spring-modulith/reference/fundamentals.html). The ArchUnit user guide describes rules over classes, members, accesses and dependencies, and has no model of string contents (https://www.archunit.org/userguide/html/000_Index.html).

### 8. Own lines the check needs

Counted with `wc -l` on 2026-12-16, including imports and blank lines.

| What | Lines |
|---|---|
| Per slice: declarations | 0 |
| Per event: `@DomainEvent` and its import | 2 (the generator writes them) |
| Per API module: `api(libs.jmolecules.events)` | 1, plus 2 in the version catalog once |
| The structure test below: `verify()` plus the one rule | 17 |
| The same check inside this spike, `verifyStructure` with its comment | 7 |
| This spike's `OnlyEventsCrossTest`, with the four failure cases | 98 |
| Its fixtures: `InjectsCheckoutBean`, `UsesCheckoutType`, `Shipping`, `NotAnEvent` | 15 + 11 + 11 + 5 = 42 |
| Fence: `implementation(project(":checkout-api"))` instead of `project(":checkout")` in the consumer's build | 1 |
| Fence proof: the test task setting in `payment/build.gradle.kts`, plus `PaymentCompileFenceTest` | 6 + 46 = 52 |

The whole spike is 308 lines without this README (309 on 2026-12-13).

## Also tried, 2026-12-13: declared dependencies

The first run put the events into `example.shop.checkout.events`, marked `@NamedInterface("events")`, and kept `Checkout` and `Order` in checkout's base package. Each slice's `package-info.java` declared `@ApplicationModule(allowedDependencies = "checkout :: events")`, or `{}` for a slice that uses no other slice. It works: `verify()` rejected payment's use of `Checkout` and `Order` with `Allowed targets: checkout :: events.`, and a slice with `{}` could not use the event. Those tests are replaced by points 2 and 3 and are gone.

It costs more than the layout above:

- a declaration per slice (one annotation, 5 lines per `package-info.java`), plus `@NamedInterface` per producer (5 lines);
- an own check that every slice declares one, because an undeclared slice is not restricted at all. Finding from the 2026-12-13 run (CI test `aSliceWithoutAllowedDependenciesPassesVerifyButNotTheDeclarationCheck`, now removed): a slice without `package-info.java` that took an `Order` from checkout's base package passed `verify()`. The check was three lines on `ApplicationModuleInformation.of(module.getBasePackage()).getDeclaredDependencies()`, failing on `ApplicationModule.OPEN_TOKEN`; its structure test was 17 lines.

The layout above needs neither: what a slice exposes follows from where a class lives, and a new slice is restricted from its first class (point 4).

## Not proven here

- HTTP and SQL between slices: point 7.
- The rule with `.and().doNotHaveSimpleName("package-info")` for blueprints that keep `package-info.java` in base packages: point 5, not tried.
- An event generator that writes `@DomainEvent`. S4's generator wrote into the base package; adding the annotation to its output was not tried.
- Shared modules (`@Modulithic(sharedModules)`) with this layout: not tried.
- The event flow at runtime. S4 showed it end to end on PostgreSQL; this spike starts no application context.

## Recommendation

Use the package layout, the one rule and the fence. All are the framework's own and cost very little:

1. Each slice's events live in its base package, in its API module, annotated `@DomainEvent`; a generator writes them there. Everything else lives below the base package. Other slices depend on the API module only, never on the implementation module.
2. One structure test runs `verify()` plus the one rule, so any other use of another slice's code, and any non-event class in a base package, fails the build.
3. HTTP calls and SQL between slices are a review item (point 7).

### Text for the blueprint's RULES.md

> **1. A slice's base package holds only its events.** Everything else lives below it.
>
> **2. Slices exchange only events.** A slice never calls another slice's code or reads its tables. It keeps its own copy of the data it needs, filled from the other slice's events.
>
> How they are checked:
> - The structure test runs Spring Modulith's `verify()`, which exposes only a slice's base package, plus one ArchUnit rule: every class directly in a slice's base package is annotated `@DomainEvent`. Any other use of another slice's types or beans, and any non-event class in a base package, fails the build.
> - A slice's events live in its API module. Another slice's build depends only on that API module, so the compiler rejects the rest of the slice.
> - HTTP calls to another slice and SQL on another slice's tables are not visible to these checks. Code review checks them.

### The test for the blueprint's structure test kind

```java
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import org.jmolecules.event.annotation.DomainEvent;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.VerificationOptions;

class ModularityTest {

    @Test
    void slicesExchangeOnlyEvents() {
        var modules = ApplicationModules.of(Application.class);
        var basePackages = modules.stream().map(module -> module.getBasePackage().getName()).toArray(String[]::new);
        var onlyEventsInBasePackages = classes().that().resideInAnyPackage(basePackages)
                .should().beAnnotatedWith(DomainEvent.class);
        modules.verify(VerificationOptions.defaults().andAdditionalVerifications(onlyEventsInBasePackages));
    }
}
```

It lives in the module that contains all slices (`app`) and needs `spring-modulith-starter-test` and `jmolecules-events`. Its body is the same as `verifyStructure` in this spike, which all five `OnlyEventsCrossTest` cases run; the class itself is not compiled here (reading).
