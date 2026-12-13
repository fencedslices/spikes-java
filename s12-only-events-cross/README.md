# s12: Only events cross between slices

Run on 2026-12-13. Re-run on 2026-12-13 after review: two more fixtures (a slice that allows nothing, and a slice that declares nothing), the declaration check, and the compile-fence test moved from Gradle TestKit to the JDK's compiler.

## Question

The rule to check: between slices only events cross. A slice never calls another slice's API, by Java call or by HTTP, and never reads its tables. It keeps its own copy of what it needs, filled from the producer's events. Can Spring Modulith and the Gradle module layout enforce the Java side of that rule with the framework's own checks, so that exactly one dependency is allowed: the producer's event types in its API module?

Terms. A *slice* is one Spring Modulith application module, such as `checkout`; its *base package* is `example.shop.<slice>`. Its *API module* is the Gradle subproject `<slice>-api`, which holds the events other slices may use.
A *named interface* is a package that Modulith lets other modules use, declared with `@NamedInterface`; the base package is the module's unnamed interface.
The *fence* is the Gradle dependency rule: a consumer depends on the producer's API module only, so the rest of the producer is not on its compile class path. Spike [S4](../s4-event-classes/) showed that an API jar and an implementation jar form one Modulith module.

## Research it comes from

Blueprint issue: only events cross between slices, 2026-12-13, in the blueprint repository (private for now).

## Layout

| Subproject | Holds | Depends on |
|---|---|---|
| `checkout-api` | `example.shop.checkout.events.OrderPlaced` (a record), and `package-info.java` with `@NamedInterface("events")` | `spring-modulith-api` |
| `checkout` | `package-info.java` with `@ApplicationModule(allowedDependencies = {})`; `Checkout` (an empty `@Service`) and `Order` (a record), both in checkout's base package | `checkout-api`, `spring-context` |
| `payment` | `package-info.java` with `@ApplicationModule(allowedDependencies = "checkout :: events")`; `PaymentListener`, an empty `@ApplicationModuleListener` for `OrderPlaced` | `checkout-api`, `spring-modulith-events-api` |
| `app` | `example.shop.ShopApplication`, and `OnlyEventsCrossTest` with its test-only fixtures | all |

The test-only fixtures in `app/src/test/java/example/shop/`:

| Fixture | Breaks the rule by |
|---|---|
| `payment/InjectsCheckoutBean` | injecting `Checkout`, a bean from checkout's base package |
| `payment/UsesCheckoutType` | taking an `Order`, a type from checkout's base package |
| `audit/` (`package-info` with `allowedDependencies = {}`, `AuditLog`) | using `OrderPlaced` although its slice allows no dependency |
| `shipping/Shipping` (no `package-info`) | declaring no `allowedDependencies`, and taking an `Order` |

S4 generated its event classes into the slice's base package. With this layout the generator's target package becomes `<slice>.events`, the package marked `@NamedInterface("events")`.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The repository's JDK; its `javax.tools` compiler runs the fence test |
| Spring Boot | 4.2.0 | Latest release on Maven Central on 2026-12-13 |
| Spring Modulith | 2.2.0 (BOM) | Latest release on Maven Central on 2026-12-13 |
| ArchUnit | 1.5.1 | The version Spring Modulith 2.2.0 brings; used only for its `ImportOption` |

## Results

Run with:

```
./gradlew --project-dir s12-only-events-cross check
```

All 6 tests pass: `OnlyEventsCrossTest` 5, `PaymentCompileFenceTest` 1. Nothing is `@Disabled`.

**Overall: works.** Each slice declares `allowedDependencies`, and a check in the same test makes sure it does. With that, Modulith's `verify()` lets payment use checkout's `events` named interface and rejects any other type of checkout, bean or not. The fence refuses the same use at compile time. HTTP and SQL between slices are not visible to either (point 5).

**How the fixtures stay in every build.** By default `ApplicationModules.of` leaves test classes out (`ImportOption.DoNotIncludeTests`), so `slicesExchangeOnlyEvents` sees only the real slices. Each failing case passes an `ImportOption` that takes the main classes plus one fixture's class files, so the result is the same in every run.

### 1. `verify()` passes when payment uses only `checkout :: events`: works

CI test: `OnlyEventsCrossTest.slicesExchangeOnlyEvents`. It runs `ApplicationModules.of(ShopApplication.class)`, and asserts that payment depends on checkout and that `OrderPlaced` is in checkout's named interface `events`, so the check has something to check. It then calls `verify()`, which passes, and the declaration check of point 7, which passes for `checkout` and `payment`.

### 2. Injecting a bean from checkout's base package fails `verify()`: works

CI test: `OnlyEventsCrossTest.injectingABeanFromCheckoutsBasePackageFailsVerify`, with `payment/InjectsCheckoutBean`. `verify()` throws `org.springframework.modulith.core.Violations`, and the test asserts the whole message:

```
- Module 'payment' depends on module 'checkout' via example.shop.payment.InjectsCheckoutBean -> example.shop.checkout.Checkout. Allowed targets: checkout :: events.
```

### 3. Using a type from checkout's base package, not in the named interface, fails `verify()`: works

CI test: `OnlyEventsCrossTest.usingATypeFromCheckoutsBasePackageFailsVerify`, with `payment/UsesCheckoutType`, which is not a bean. `verify()` throws `Violations` with:

```
- Module 'payment' depends on module 'checkout' via example.shop.payment.UsesCheckoutType -> example.shop.checkout.Order. Allowed targets: checkout :: events.
```

Points 2 and 3 also show that `verify()` does not depend on the fence: the fixtures are compiled in `app`, whose class path has all of checkout, and `verify()` still rejects them.

### 4. The fence refuses checkout's classes in payment: works

CI test: `PaymentCompileFenceTest.checkoutsEventCompilesButCheckoutsBeanDoesNot`, the approach of S4. Gradle passes payment's main compile class path to the test as a system property. The test compiles two one-line classes with the JDK's compiler (`javax.tools.ToolProvider`), in the same JVM. One imports `example.shop.checkout.events.OrderPlaced` and compiles. The other imports `example.shop.checkout.Checkout` and fails with:

```
package example.shop.checkout does not exist
```

The package does not exist for payment at all, because `checkout-api` has only `example.shop.checkout.events`.

The fence and `verify()` guard different things. The fence holds only as long as no one adds `project(":checkout")` to payment's build; `verify()` holds whatever the build says (points 2 and 3). If `checkout-api` ever held a type outside `events`, the fence would let payment compile against it and `verify()` would still reject it. That follows from point 3 and from S4's result that Modulith groups by package, not by jar (reasoning, not tried here).

### 5. What `verify()` cannot see: review only for HTTP and SQL

- **An HTTP call to another slice inside the application.** To Modulith and ArchUnit, a `RestClient` call to `/checkout/orders/{id}` is a dependency on `RestClient` and a string; the target slice is not visible. ArchUnit could forbid a slice from using HTTP client types at all (`noClasses().that().resideInAPackage("..payment..").should().dependOnClassesThat().belongToAnyOf(RestClient.class, ...)`), but that also forbids calls to external services, so it does not fit as a general rule.
- **SQL that reads another slice's tables.** A `JdbcClient` or `@Query` string that names checkout's table is a string constant; neither Modulith nor ArchUnit models it. A check would have to come from the database, with one schema and one role per slice and grants. That is not a Spring or ArchUnit check and was not tried here.

Reading, 2026-12-13: the Spring Modulith verification page lists three rules (no cycles; access to other modules through API packages only; explicitly allowed dependencies only), plus jMolecules rules when that library is present. Neither that page nor the fundamentals page mentions HTTP, SQL, JDBC or tables (https://docs.spring.io/spring-modulith/reference/verification.html, https://docs.spring.io/spring-modulith/reference/fundamentals.html). The ArchUnit user guide describes rules over classes, members, accesses and dependencies, and has no model of string contents (https://www.archunit.org/userguide/html/000_Index.html).

### 6. A slice with `allowedDependencies = {}` cannot use another slice's event: works

CI test: `OnlyEventsCrossTest.aSliceThatAllowsNothingCannotUseAnEvent`, with the `audit/` fixture. `verify()` throws `Violations` with:

```
- Module 'audit' depends on named interface(s) 'checkout :: events' via example.shop.audit.AuditLog -> example.shop.checkout.events.OrderPlaced. Allowed targets: none.
```

`{}` allows nothing except the modules listed in `@Modulithic(sharedModules = …)`, which every closed module may use. Read in `spring-modulith-core` 2.2.0: `ApplicationModule.getAllowedDependencies` adds all shared modules to the declared ones (no shared module is declared here, so not tried).

### 7. Leaving out `allowedDependencies`: `verify()` does not catch it, the declaration check does

CI test: `OnlyEventsCrossTest.aSliceWithoutAllowedDependenciesPassesVerifyButNotTheDeclarationCheck`, with the `shipping/` fixture, which takes an `Order` from checkout's base package and has no `package-info`. `verify()` passes: without the annotation the dependencies are not restricted, and the base package is checkout's unnamed interface. The declaration check fails, and the test asserts that its message starts with `[allowedDependencies of slice 'shipping']`.

The declaration check uses Modulith's public API:

```java
modules.forEach(module -> assertThat(ApplicationModuleInformation.of(module.getBasePackage()).getDeclaredDependencies())
        .as("allowedDependencies of slice '%s'", module.getIdentifier())
        .doesNotContain(org.springframework.modulith.ApplicationModule.OPEN_TOKEN));
```

`getDeclaredDependencies()` returns the single `OPEN_TOKEN` when a package has no `@ApplicationModule` or keeps the attribute's default. Modulith 2.2.0 has no switch that turns this check on for all modules (reading, in the 2.2.0 jars):

- `VerificationOptions` only adds or removes extra ArchUnit rules (`withAdditionalVerifications`, `andAdditionalVerifications`, `withoutAdditionalVerifications`).
- The detection strategy `explicitly-annotated` (`ApplicationModuleDetectionStrategy.explicitlyAnnotated()`) makes only annotated packages into modules. An unannotated slice is then not a module at all, so it is hidden from `verify()` rather than reported.

### 8. Own lines the check needs

Counted with `wc -l` on 2026-12-13, including imports and blank lines.

| Variant | What | Lines |
|---|---|---|
| Modulith | `@NamedInterface("events")` in the producer's `events/package-info.java` | 5 (one annotation) |
| Modulith | `@ApplicationModule(allowedDependencies = …)` in each slice's `package-info.java` | 5 per slice (one annotation) |
| Modulith | The structure test below: `verify()` plus the declaration check | 17 |
| Modulith | This spike's `OnlyEventsCrossTest`, with the four failure cases | 79 |
| Modulith | Its fixtures: `InjectsCheckoutBean`, `UsesCheckoutType`, `audit/` (2 files), `Shipping` | 15 + 11 + 15 + 11 = 52 |
| Fence | `implementation(project(":checkout-api"))` instead of `project(":checkout")` in the consumer's build | 1 |
| Fence | This spike's proof: the test task setting in `payment/build.gradle.kts`, plus `PaymentCompileFenceTest` | 6 + 46 = 52 |

The whole spike is 309 lines without this README.

## Not proven here

- HTTP and SQL between slices: point 5.
- `{}` together with `@Modulithic(sharedModules)`: read in the jar, not tried (point 6).
- The event flow at runtime. S4 showed it end to end on PostgreSQL; this spike starts no application context.

## Recommendation

Use both guards. They are the framework's own and cost very little:

1. Each slice has an API module that holds only its event types, in the package `<slice>.events` marked `@NamedInterface("events")`; a generator writes into that package. Other slices depend on that API module only, never on the implementation module.
2. Each slice's base `package-info.java` declares `@ApplicationModule(allowedDependencies = { ... })` with only `"<producer> :: events"` entries. A slice that consumes nothing declares `{}`, which allows nothing except `@Modulithic(sharedModules)` modules.
3. One structure test runs `verify()` and the declaration check, so a slice that leaves out `allowedDependencies` fails the build (point 7).
4. HTTP calls and SQL between slices are a review item (point 5).

### Text for the blueprint's RULES.md, rule 2

> **2. Slices exchange only events.** A slice never calls another slice's API or reads its tables. It keeps its own copy of what it needs, filled from the other slice's events.
>
> How it is checked:
> - A slice's events live in its API module, in the package `<slice>.events`, marked `@NamedInterface("events")`. Another slice's build depends only on that API module, so the compiler rejects any other class of the slice.
> - Each slice's `package-info.java` declares `@ApplicationModule(allowedDependencies = …)` with only `"<other slice> :: events"` entries, or `{}`, which allows nothing except `@Modulithic(sharedModules)` modules. The structure test fails the build when a slice declares nothing, and runs Spring Modulith's `verify()`, which fails the build on any other use of another slice's types or beans.
> - HTTP calls to another slice and SQL on another slice's tables are not visible to these checks. Code review checks them.

### The test for the blueprint's structure test kind

```java
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModuleInformation;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    @Test
    void slicesExchangeOnlyEvents() {
        var modules = ApplicationModules.of(Application.class);
        modules.forEach(module -> assertThat(ApplicationModuleInformation.of(module.getBasePackage()).getDeclaredDependencies())
                .as("allowedDependencies of slice '%s'", module.getIdentifier())
                .doesNotContain(org.springframework.modulith.ApplicationModule.OPEN_TOKEN));
        modules.verify();
    }
}
```

It lives in the module that contains all slices (`app`) and needs `spring-modulith-starter-test`.
