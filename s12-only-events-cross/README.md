# s12: Only events cross between slices

Run on 2026-12-13 with declared dependencies (see "Also tried, 2026-12-13"). Run again on 2026-12-16 with the layout below, which needs no declaration at all.

## Question

The rule to check: between slices only events cross. A slice never calls another slice's code, by Java call or by HTTP, and never reads its tables. It keeps its own copy of the data it needs, filled from the other slice's events. Can Spring Modulith and the Gradle module layout enforce the Java side of that rule with the framework's own checks, so that exactly one dependency is allowed: the producer's event types in its API module? And can that work from package names alone, with nothing declared per slice?

Terms. A *slice* is one Spring Modulith application module, such as `checkout`; its *base package* is `example.shop.<slice>`. Its *API module* is the Gradle subproject `<slice>-api`, which holds the events other slices may use. By default Modulith exposes a module's base package only; its sub-packages, such as `example.shop.checkout.internal`, are hidden from other modules.
The *fence* is the Gradle dependency rule: a consumer depends on the producer's API module only, so the rest of the producer is not on its compile class path. Spike [S4](../s4-event-classes/) showed that an API jar and an implementation jar form one Modulith module.

## Research it comes from

Blueprint issue: only events cross between slices, 2026-12-13, in the blueprint repository (private for now).

## Result

**Works, from package names alone.** Rules:

1. A slice's base package holds only its events and their helper types; everything else lives below it.
2. Slices exchange only events.

With these rules, Modulith's default `verify()` lets payment use checkout's event and rejects any other type of checkout, bean or not, although payment declares nothing. One ArchUnit rule, run by Modulith with `verify()`, fails the build when a top-level class in a slice's base package carries neither jMolecules' event marker nor its value-object marker. The rule checks the marker only: whether a class marked `ValueObject` really belongs to an event is a review item. Nothing is declared per slice: no `package-info.java`, no `allowedDependencies`, no `@NamedInterface`. The fence refuses the same use at compile time. HTTP and SQL between slices are not visible to either (point 7).

## Layout

| Subproject | Holds | Depends on |
|---|---|---|
| `checkout-api` | `example.shop.checkout.OrderPlaced`, a record that implements jMolecules' `DomainEvent` interface, in checkout's base package | `jmolecules-events`, `jmolecules-ddd` |
| `checkout` | `example.shop.checkout.internal.Checkout` (an empty `@Service`) and `example.shop.checkout.internal.Order` (a record) | `checkout-api`, `spring-context` |
| `payment` | `example.shop.payment.internal.PaymentListener`, an empty `@ApplicationModuleListener` for `OrderPlaced` | `checkout-api`, `spring-modulith-events-api` |
| `app` | `example.shop.ShopApplication`, and `OnlyEventsCrossTest` with its test-only fixtures | all |

The test-only fixtures in `app/src/test/java/example/shop/`:

| Fixture | What it is |
|---|---|
| `payment/internal/InjectsCheckoutBean` | injects `Checkout`, a bean from checkout's internal package: must fail |
| `payment/internal/UsesCheckoutType` | takes an `Order`, a type from checkout's internal package: must fail |
| `checkout/NotAnEvent` | a record directly in checkout's base package, without a marker: must fail |
| `checkout/OrderCancelled` | an event marked with the annotation `@DomainEvent`, with a nested enum `Reason`: must pass |
| `checkout/CancelledBy` | a top-level helper type of `OrderCancelled` that implements `ValueObject`: must pass |
| `checkout/package-info` | `@NullMarked` (JSpecify) on checkout's base package: must pass |

A slice's own `@Configuration` classes sit below its base package like the rest of its code. A test-only `@SpringBootApplication`, as in [S7](../s7-slice-tests/), lives in test sources, which `ApplicationModules.of` leaves out by default (`ImportOption.DoNotIncludeTests`; seen in CI: `slicesExchangeOnlyEvents` does not see this spike's test-only fixtures).

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The repository's JDK; its `javax.tools` compiler runs the fence test |
| Spring Boot | 4.2.0 | Latest release on Maven Central on 2026-12-13 |
| Spring Modulith | 2.2.0 (BOM) | Latest release on Maven Central on 2026-12-13 |
| ArchUnit | 1.5.1 | The version Spring Modulith 2.2.0 brings |
| jMolecules (`jmolecules-events`, `jmolecules-ddd`) | 2.0.1 | The version Spring Modulith 2.2.0 names as its optional dependency (reading, the POMs of `spring-modulith-events-api` and `spring-modulith-core`); neither BOM manages it |

## Results

Run with:

```
./gradlew --project-dir s12-only-events-cross check
```

All 7 tests pass: `OnlyEventsCrossTest` 6, `PaymentCompileFenceTest` 1. Nothing is `@Disabled`.

Every `OnlyEventsCrossTest` case runs the same structure check, `verifyStructure`: Modulith's `verify()` with one extra ArchUnit rule. Its code is the test under "The test for the blueprint's structure test kind". The failing cases compare the message's lines with the expected ones in any order, because a message holds several violations.

**How the fixtures stay in every build.** By default `ApplicationModules.of` leaves test classes out, so `slicesExchangeOnlyEvents` sees only the real slices. The other cases pass an `ImportOption` that takes the main classes plus the named fixtures' class files, so the result is the same in every run.

### 1. The structure check passes when payment uses only checkout's event: works

CI test: `OnlyEventsCrossTest.slicesExchangeOnlyEvents`. It asserts that payment depends on checkout, that checkout exposes `OrderPlaced`, and that Modulith lists `OrderPlaced` as checkout's only published event, so the check has something to check. It then runs the structure check, which passes. Modulith counts a class as an event when it implements `org.jmolecules.event.types.DomainEvent` or is annotated `org.jmolecules.event.annotation.DomainEvent` (reading, `ApplicationModule.findPublishedEvents` in `spring-modulith-core` 2.2.0 with `javap`; this test shows it for the interface, test 4 for the annotation).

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

CI test: `OnlyEventsCrossTest.usingATypeFromCheckoutsInternalsFails`, with `payment/internal/UsesCheckoutType`, which is not a bean. Its method only takes the type and calls nothing on it, so no message line depends on a source line number:

```
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!
Order declares parameter Order.amountOf(Order) in (UsesCheckoutType.java:0)
- Module 'payment' depends on non-exposed type example.shop.checkout.internal.Order within module 'checkout'!
Method <example.shop.payment.internal.UsesCheckoutType.amountOf(example.shop.checkout.internal.Order)> has parameter of type <example.shop.checkout.internal.Order> in (UsesCheckoutType.java:0)
```

Payment declares nothing, so this also shows that a slice with no declaration is restricted. With declared dependencies, a slice that declared nothing passed `verify()` ("Also tried, 2026-12-13").

Points 2 and 3 also show that `verify()` does not depend on the fence: the fixtures are compiled in `app`, whose class path has all of checkout, and `verify()` still rejects them.

### 4. Events, their nested types, value objects and a `package-info` pass the rule: works

CI test: `OnlyEventsCrossTest.anAnnotatedEventWithANestedTypeAValueObjectAndAPackageInfoPasses`, with `checkout/OrderCancelled` (annotated, with the nested enum `OrderCancelled.Reason`), `checkout/CancelledBy` (implements `org.jmolecules.ddd.types.ValueObject`) and `checkout/package-info` (`@NullMarked`). The test asserts that Modulith lists `OrderPlaced` and `OrderCancelled` as checkout's published events, and that the structure check passes.

Each part of the rule is needed (**manual try**, 2026-12-16, each change undone afterwards):

- without `areTopLevelClasses()`, this test fails on `example.shop.checkout.OrderCancelled$Reason`;
- without `doNotHaveSimpleName("package-info")`, it fails on `example.shop.checkout.package-info`: ArchUnit imports a `package-info` as a class.

Nested types travel with their event. Top-level helper types must stay in the base package too: moved to a sub-package, they would no longer be exposed, and Modulith would reject a consumer that uses the event's fields (reading). jsonschema2pojo writes the class of a nested schema object as a top-level class into the event's package, and an inline enum as a nested type (reading, not tried here; see "Not proven").

### 5. A class in a slice's base package that is neither an event nor a value object fails: works

CI test: `OnlyEventsCrossTest.aClassInASlicesBasePackageThatIsNotAnEventFails`, with `checkout/NotAnEvent`, a record in `example.shop.checkout` without a marker. The message is one line:

```
- Class <example.shop.checkout.NotAnEvent> does not implement org.jmolecules.ddd.types.ValueObject in (NotAnEvent.java:0) and Class <example.shop.checkout.NotAnEvent> does not implement org.jmolecules.event.types.DomainEvent in (NotAnEvent.java:0) and Class <example.shop.checkout.NotAnEvent> is not annotated with @DomainEvent in (NotAnEvent.java:0)
```

Without the rule, `NotAnEvent` would be exposed to every other slice, since Modulith exposes the base package. The rule is plain ArchUnit, given to Modulith's `verify` (reading, `spring-modulith-core` 2.2.0 with `javap`: `ApplicationModules.verify(VerificationOptions)`, `VerificationOptions.defaults().andAdditionalVerifications(ArchRule...)`; the extra rules are evaluated against the same classes as `verify()`).

`resideInAnyPackage` with package names without `..` matches those packages only, not their sub-packages (CI test 1: `Checkout`, `Order` and `PaymentListener` sit in `.internal` without a marker, and the check passes). A non-event class in a sub-package such as `checkout.events` is therefore not checked by the rule; it is not exposed either (**manual try**, 2026-12-16: an unused non-event in `checkout.events` passed the rule, and Modulith rejected payment using it). The base packages come from Modulith, so a new slice is covered without a change to the test.

How to tell an event or helper type, weighed:

| Criterion | Generator can meet it | ArchUnit checks it | Catches a stray record or DTO |
|---|---|---|---|
| jMolecules interface, `DomainEvent` or `ValueObject` | yes: jsonschema2pojo's schema keyword `javaInterfaces` | `implement(...)` | yes |
| jMolecules annotation `@DomainEvent` | only with an own annotator class (`customAnnotator`) | `beAnnotatedWith(...)` | yes |
| A marker interface of our own | yes: `javaInterfaces` | `implement(...)` | yes, but Modulith does not count it as an event, and jMolecules already has one |
| Class comes from the `-api` module | yes | only by inspecting each class's source location: own code | yes |
| Class is a record | no: jsonschema2pojo writes plain classes | `beRecords()` | no: a request or view record passes |
| Name in past tense | yes | only a name pattern, and English tense is not a pattern | no |
| No rule at all | nothing to meet | nothing to check | no: a non-event class in a base package is exposed without anyone noticing |

The jsonschema2pojo column is reading: in `jsonschema2pojo-core` 1.3.3, `ObjectRule` reads the keyword `javaInterfaces`, and `GenerationConfig` offers annotations only through the fixed styles and `getCustomAnnotator()` (`javap`). The rule accepts the interface and the annotation, so hand-written events can use either; the interface is the recommendation, because the generator can set it without own code.

jMolecules is what Spring Modulith already knows: `spring-modulith-events-api` and `spring-modulith-core` list `jmolecules-events` and `jmolecules-ddd` as optional dependencies (reading, their 2.2.0 POMs). Having them on the class path does not switch on Modulith's jMolecules rules: `VerificationOptions.defaults()` adds them only when `org.jmolecules.archunit.JMoleculesDddRules` or `JMoleculesArchitectureRules` is present (reading, `Types.JMoleculesTypes.getRules()` with `javap`; seen in CI: test 1 passes with both jars and no further rule fires). The public API of `VerificationOptions`, `ApplicationModules` and `ApplicationModule` 2.2.0 has no switch that limits a base package to some types (reading, `javap`).

`ValueObject` fits a helper type of an event: it is data without identity, owned by the event. jMolecules' marker says nothing about mutability, so classes generated by jsonschema2pojo can carry it.

Mutation check (**manual try**, 2026-12-16): removing `implements DomainEvent` from `OrderPlaced` failed 5 of the 6 structure tests (all except `slicesWithoutEventsPass`); restored afterwards.

### 6. Slices without events pass the rule: works

CI test: `OnlyEventsCrossTest.slicesWithoutEventsPass`. It imports the main classes without `OrderPlaced`, asserts that checkout publishes no event, and runs the structure check, which passes. Without `.allowEmptyShould(true)`, it fails (**manual try**, 2026-12-16, undone afterwards) with `Rule 'classes that reside in any package ['example.shop.checkout', 'example.shop.payment'] and are top level classes and do not have simple name 'package-info' should implement org.jmolecules.event.types.DomainEvent or should implement org.jmolecules.ddd.types.ValueObject or should be annotated with @DomainEvent' failed to check any classes. ...`. A new application whose slices have no events yet would hit that.

### 7. The fence refuses checkout's internals in payment: works

CI test: `PaymentCompileFenceTest.checkoutsEventCompilesButCheckoutsBeanDoesNot`, the approach of S4. Gradle passes payment's main compile class path to the test as a system property. The test compiles two one-line classes with the JDK's compiler (`javax.tools.ToolProvider`), in the same JVM. One imports `example.shop.checkout.OrderPlaced` and compiles. The other imports `example.shop.checkout.internal.Checkout` and fails with:

```
package example.shop.checkout.internal does not exist
```

The fence and `verify()` guard different things. The fence holds only as long as no one adds `project(":checkout")` to payment's build; `verify()` holds whatever the build says (points 2 and 3). The fence does not stop a non-event class in `checkout-api`'s base package; point 5 does.

### 8. What `verify()` cannot see: review only for HTTP and SQL

- **An HTTP call to another slice inside the application.** To Modulith and ArchUnit, a `RestClient` call to `/checkout/orders/{id}` is a dependency on `RestClient` and a string; the target slice is not visible. ArchUnit could forbid a slice from using HTTP client types at all (`noClasses().that().resideInAPackage("..payment..").should().dependOnClassesThat().belongToAnyOf(RestClient.class, ...)`), but that also forbids calls to external services, so it does not fit as a general rule.
- **SQL that reads another slice's tables.** A `JdbcClient` or `@Query` string that names checkout's table is a string constant; neither Modulith nor ArchUnit models it. A check would have to come from the database, with one schema and one role per slice and grants. That is not a Spring or ArchUnit check and was not tried here.

Reading, 2026-12-13: the Spring Modulith verification page lists three rules (no cycles; access to other modules through API packages only; explicitly allowed dependencies only), plus jMolecules rules when that library is present. Neither that page nor the fundamentals page mentions HTTP, SQL, JDBC or tables (https://docs.spring.io/spring-modulith/reference/verification.html, https://docs.spring.io/spring-modulith/reference/fundamentals.html). The ArchUnit user guide describes rules over classes, members, accesses and dependencies, and has no model of string contents (https://www.archunit.org/userguide/html/000_Index.html).

### 9. Own lines

Counted with `wc -l` on 2026-12-16, including imports and blank lines.

| What | Lines |
|---|---|
| Per slice: declarations | 0 |
| Per event: `implements DomainEvent` and its import (with jsonschema2pojo: one `javaInterfaces` entry in the schema) | 2 |
| Per API module: the two jMolecules dependencies | 2, plus 3 in the version catalog once |
| The structure test for the blueprint, below | 22 |
| This spike's `OnlyEventsCrossTest` (its `verifyStructure` is 10 of them) | 116 |
| Its fixtures: `InjectsCheckoutBean`, `UsesCheckoutType`, `NotAnEvent`, `OrderCancelled`, `CancelledBy`, `package-info` | 15 + 11 + 5 + 12 + 7 + 5 = 55 |
| Fence: `implementation(project(":checkout-api"))` instead of `project(":checkout")` in the consumer's build | 1 |
| Fence proof: the test task setting in `payment/build.gradle.kts`, plus `PaymentCompileFenceTest` | 6 + 46 = 52 |

The whole spike is 340 lines without this README, counting every file under this folder except READMEs (309 on 2026-12-13).

## Also tried, 2026-12-13: declared dependencies

- Events in `example.shop.checkout.events`, marked `@NamedInterface("events")`; each slice's `package-info.java` declared `@ApplicationModule(allowedDependencies = "checkout :: events")`, or `{}`. It worked: `verify()` rejected payment's use of `Checkout` and `Order` (`Allowed targets: checkout :: events.`), and a slice with `{}` could not use the event.
- An undeclared slice is not restricted at all: a slice without `package-info.java` that took an `Order` from checkout's base package passed `verify()` (finding of the 2026-12-13 run, CI test `aSliceWithoutAllowedDependenciesPassesVerifyButNotTheDeclarationCheck`, now removed). So it needed an own check that every slice declares one, three lines on `ApplicationModuleInformation.getDeclaredDependencies()` against `ApplicationModule.OPEN_TOKEN`.
- Cost: 5 lines of `package-info.java` per slice and per producer's `events` package, plus that own check. The layout above needs neither; its tests replace the earlier ones.

## Not proven here

- HTTP and SQL between slices: point 8.
- jsonschema2pojo output with this rule: that `javaInterfaces` puts `DomainEvent` and `ValueObject` on the generated classes, that nested schema objects become top-level classes in the event's package and inline enums nested types (reading, not tried). S4 generated `OrderPlaced` into the base package with jsonschema2pojo (reading, S4's README and build).
- Classes in the application's root package (`example.shop`) belong to no slice and are not covered by the rule.
- Shared modules (`@Modulithic(sharedModules)`) with this layout.
- The event flow at runtime. S4 showed it end to end on PostgreSQL; this spike starts no application context.

## Recommendation

Use the package layout, the one rule and the fence. All are the framework's own and cost very little:

1. Each slice's events live in its base package, in its API module, and implement jMolecules' `DomainEvent`; their top-level helper types stay next to them and implement `ValueObject`. A generator writes them there. Everything else lives below the base package. Other slices depend on the API module only, never on the implementation module.
2. One structure test runs `verify()` plus the one rule, so any other use of another slice's code, and any class in a base package without a marker, fails the build. Review checks that a `ValueObject` really is an event's helper type.
3. HTTP calls and SQL between slices are a review item (point 8).

### Text for the blueprint's RULES.md

> **1. A slice's base package holds only its events and their helper types.** Everything else lives below it.
>
> **2. Slices exchange only events.** A slice never calls another slice's code or reads its tables. It keeps its own copy of the data it needs, filled from the other slice's events.
>
> How they are checked:
> - The structure test runs Spring Modulith's `verify()`, which exposes only a slice's base package, plus one ArchUnit rule: every top-level class directly in a slice's base package implements jMolecules' `DomainEvent` (an event) or `ValueObject` (a helper type of an event); the `@DomainEvent` annotation is accepted too. Any other use of another slice's types or beans, and any class in a base package without a marker, fails the build. Review checks that a class marked `ValueObject` really is an event's helper type.
> - A slice's events live in its API module. Another slice's build depends only on that API module, so the compiler rejects the rest of the slice.
> - HTTP calls to another slice and SQL on another slice's tables are not visible to these checks. Code review checks them.

### The test for the blueprint's structure test kind

```java
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

import org.jmolecules.ddd.types.ValueObject;
import org.jmolecules.event.types.DomainEvent;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.VerificationOptions;

class ModularityTest {

    @Test
    void slicesExchangeOnlyEvents() {
        var modules = ApplicationModules.of(Application.class);
        var basePackages = modules.stream().map(module -> module.getBasePackage().getName()).toArray(String[]::new);
        var onlyEventsInBasePackages = classes().that().resideInAnyPackage(basePackages)
                .and().areTopLevelClasses().and().doNotHaveSimpleName("package-info")
                .should().implement(DomainEvent.class).orShould().implement(ValueObject.class)
                .orShould().beAnnotatedWith(org.jmolecules.event.annotation.DomainEvent.class)
                .allowEmptyShould(true);
        modules.verify(VerificationOptions.defaults().andAdditionalVerifications(onlyEventsInBasePackages));
    }
}
```

It lives in the module that contains all slices (`app`) and needs `spring-modulith-starter-test`, `jmolecules-events` and `jmolecules-ddd`. Its body is the same as `verifyStructure` in this spike, which all six `OnlyEventsCrossTest` cases run; the class itself is not compiled here (reading).
