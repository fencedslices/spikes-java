# s12: Only events cross between slices

Run on 2026-12-13.

## Question

The rule to check: between slices only events cross. A slice never calls another slice's API, by Java call or by HTTP, and never reads its tables. It keeps its own copy of what it needs, filled from the producer's events. Can Spring Modulith and the Gradle module layout enforce the Java side of that rule with the framework's own checks, so that exactly one dependency is allowed: the producer's event types in its API module?

## Research it comes from

Blueprint issue #32, only events cross between slices, 2026-12-13.

## Layout

| Subproject | Holds | Depends on |
|---|---|---|
| `checkout-api` | `example.shop.checkout.events.OrderPlaced` (a record), and `package-info.java` with `@NamedInterface("events")` | `spring-modulith-api` |
| `checkout` | `example.shop.checkout.Checkout` (a `@Service` that publishes `OrderPlaced`) and `example.shop.checkout.Order` (a record), both in checkout's base package | `checkout-api`, `spring-context` |
| `payment` | `package-info.java` with `@ApplicationModule(allowedDependencies = "checkout :: events")`; `PaymentListener`, an `@ApplicationModuleListener` that keeps payment's own copy of the amounts due | `checkout-api` only |
| `app` | `example.shop.ShopApplication`, and the Modulith test with its two test-only violation classes | all |

As spike S4 showed, Modulith groups by package, not by jar: `checkout-api.jar` and `checkout.jar` form one module, `checkout`.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository; TestKit comes from the same distribution |
| Java toolchain | 25 | The repository's JDK |
| Spring Boot | 4.2.0 | Latest release on Maven Central on 2026-12-13 |
| Spring Modulith | 2.2.0 (BOM) | Latest release on Maven Central on 2026-12-13 |
| ArchUnit | 1.5.1 | The version Spring Modulith 2.2.0 brings; used only for its `ImportOption` |

## Results

Run with:

```
./gradlew --project-dir s12-only-events-cross check
```

All 4 tests pass: `OnlyEventsCrossTest` 3, `PaymentCompileFenceTest` 1. Nothing is `@Disabled`.

**Overall: works.** Modulith's `verify()` lets payment use checkout's `events` named interface and rejects any other type of checkout, bean or not. The Gradle layout refuses the same use at compile time. Neither sees HTTP calls or SQL.

### 1. `verify()` passes when payment uses only `checkout :: events`: works

CI test: `OnlyEventsCrossTest.paymentUsesOnlyCheckoutsEvents`. It runs `ApplicationModules.of(ShopApplication.class)`, asserts that payment depends on checkout and that `OrderPlaced` is in checkout's named interface `events`, so the check has something to check, and then calls `verify()`, which passes.

### 2. Injecting a bean from checkout's base package fails `verify()`: works

CI test: `OnlyEventsCrossTest.injectingABeanFromCheckoutsBasePackageFailsVerify`. The fixture is `InjectsCheckoutBean`, a test-only `@Component` in `example.shop.payment` (in `app/src/test/java`) that takes `Checkout` in its constructor. By default `ApplicationModules.of` leaves test classes out (`ImportOption.DoNotIncludeTests`), so test 1 does not see the fixture. This test passes an `ImportOption` that takes the main classes plus this one class file. The result is the same each time, and the violation stays in every build. `verify()` throws `org.springframework.modulith.core.Violations`, and the test asserts the whole message:

```
- Module 'payment' depends on module 'checkout' via example.shop.payment.InjectsCheckoutBean -> example.shop.checkout.Checkout. Allowed targets: checkout :: events.
```

### 3. Using a type from checkout's base package, not in the named interface, fails `verify()`: works

CI test: `OnlyEventsCrossTest.usingATypeFromCheckoutsBasePackageFailsVerify`. The fixture is `UsesCheckoutType`, a test-only class in `example.shop.payment` with a method that takes an `Order`. It is not a bean. `verify()` throws `Violations` with:

```
- Module 'payment' depends on module 'checkout' via example.shop.payment.UsesCheckoutType -> example.shop.checkout.Order. Allowed targets: checkout :: events.
```

The base package is a module's unnamed interface, so without `allowedDependencies` both fixtures would be allowed (reading; not tried here). With `"checkout :: events"` it is not allowed: the reference documentation says `"order :: *"` means all named interfaces *without* the base package (reading: https://docs.spring.io/spring-modulith/reference/fundamentals.html). The annotation on each consuming slice therefore carries the rule. A slice that leaves it out is checked only for cycles and internal packages.

### 4. Gradle refuses an import of checkout's classes in payment: works

CI test: `PaymentCompileFenceTest.paymentCannotImportCheckoutsImplementation`, with Gradle TestKit. The `copyFenceFixture` task (a Gradle `Sync`) copies this build's settings, build scripts and main sources into `payment/build/fence-fixture`. The test runs `:payment:compileJava` there with `GradleRunner`. It succeeds first. The test then adds a class with `import example.shop.checkout.Checkout;` to payment and runs again; the build fails, and the test asserts:

```
UsesCheckout.java:3: error: package example.shop.checkout does not exist
import example.shop.checkout.Checkout;
```

The package does not exist for payment at all, because payment's compile class path holds only `checkout-api`, which has only `example.shop.checkout.events`. TestKit's Gradle home is kept in `s12-only-events-cross/.gradle/testkit`, so a `clean` does not download every dependency again (**manual try**, 2026-12-13, timings are not asserted: locally the test took 141 s with an empty TestKit home and 28 s with a filled one; in CI, with an empty one, about 32 s).

The fence and `verify()` guard different things. The fence stops payment's own main code at compile time, but only as long as no one adds `project(":checkout")` to payment's build. `verify()` also covers the main code of `app` and of any module whose build reaches more than it should. It skips test classes unless a test imports them, as points 2 and 3 do. It narrows the API module to the named interface as well, in case `checkout-api` ever holds more than events.

### 5. What `verify()` cannot see: review only

- **An HTTP call to another slice inside the application.** To Modulith and ArchUnit, a `RestClient` call to `/checkout/orders/{id}` is a dependency on `RestClient` and a string; the target slice is not visible. ArchUnit could forbid a slice from using HTTP client types at all (`noClasses().that().resideInAPackage("..payment..").should().dependOnClassesThat().belongToAnyOf(RestClient.class, ...)`). That rule also forbids calls to external services, so it does not fit as a general rule. **Review only.**
- **SQL that reads another slice's tables.** A `JdbcClient` or `@Query` string that names `checkout`'s table is a string constant; neither Modulith nor ArchUnit models it. **Review only.** A check would have to come from the database: one schema and one role per slice, with grants. That is not a Spring or ArchUnit check and was not tried here.

Reading, 2026-12-13: the Spring Modulith verification page lists three rules (no cycles; access to other modules through API packages only; explicitly allowed dependencies only), plus jMolecules rules when that library is present. Neither that page nor the fundamentals page mentions HTTP, SQL, JDBC or tables (https://docs.spring.io/spring-modulith/reference/verification.html, https://docs.spring.io/spring-modulith/reference/fundamentals.html). The ArchUnit user guide describes rules over classes, members, accesses and dependencies, and has no model of string contents (https://www.archunit.org/userguide/html/000_Index.html).

### 6. Own lines the check needs

Counted with `wc -l` on 2026-12-13. A line is a line of the file, including imports and blank lines.

| Variant | What | Lines |
|---|---|---|
| Modulith | `@NamedInterface("events")` in the producer's `events/package-info.java` | 5 (one annotation) |
| Modulith | `@ApplicationModule(allowedDependencies = "checkout :: events")` in the consumer's `package-info.java` | 5 (one annotation) |
| Modulith | The smallest test: one class whose one test method calls `ApplicationModules.of(App.class).verify()` | about 10 |
| Modulith | This spike's `OnlyEventsCrossTest`, with the two failure cases and their fixtures | 52 + 15 + 11 = 78 |
| Gradle fence | `implementation(project(":checkout-api"))` instead of `project(":checkout")` in the consumer's build | 1 |
| Gradle fence | This spike's TestKit proof: `copyFenceFixture` and test settings in `payment/build.gradle.kts`, plus `PaymentCompileFenceTest` | 19 + 39 = 58 |

The whole spike is 283 lines, without this README.

## Not proven here

- That a slice which leaves out `allowedDependencies` is caught. It is not: `verify()` then accepts any type in the producer's base package (point 3, from reading).
- HTTP and SQL between slices (point 5): review only.
- The event flow at runtime. Spike S4 showed it end to end on PostgreSQL. This spike starts no application context.

## Recommendation

Use both guards. They are the framework's own and cost very little:

1. Each slice has an API module that holds only its event types, in a package `<slice>.events` marked `@NamedInterface("events")`. Other slices depend on that API module only, never on the implementation module.
2. Each slice's base `package-info.java` declares `@ApplicationModule(allowedDependencies = { ... })` and lists only `"<producer> :: events"` entries; a slice that consumes nothing declares `allowedDependencies = {}`, which allows no dependency at all (reading: the Javadoc of `ApplicationModule.allowedDependencies` in `spring-modulith-api` 2.2.0, whose default, a placeholder token, means unrestricted).
3. One structure test calls `ApplicationModules.of(...).verify()`.
4. HTTP calls and SQL between slices are a review item. Code review checks every new HTTP client use and every table name in SQL. The `allowedDependencies` line of each `package-info.java` is reviewed too, since leaving it out turns the check off.

The TestKit proof of the Gradle fence belongs in this spike, not in the blueprint. It starts a second Gradle build and downloads its dependencies again, and the fence is a plain Gradle dependency that a reviewer sees in the build script.

### Text for the blueprint's RULES.md, rule 2

> **2. Slices exchange only events.** A slice never calls another slice's API or reads its tables. It keeps its own copy of what it needs, filled from the other slice's events.
>
> How it is checked:
> - A slice's events live in its API module, in the package `<slice>.events`, marked `@NamedInterface("events")`. Another slice's build depends only on that API module, so the compiler rejects any other class of the slice.
> - Each slice's `package-info.java` declares `@ApplicationModule(allowedDependencies = …)` with only `"<other slice> :: events"` entries, or `{}`. The structure test runs Spring Modulith's `verify()`, which fails the build on any other use of another slice's types or beans.
> - HTTP calls to another slice and SQL on another slice's tables are not visible to these checks. Code review checks them, along with every change to an `allowedDependencies` line.

### The test for the blueprint's structure test kind

```java
class ModularityTest {

    @Test
    void slicesExchangeOnlyEvents() {
        ApplicationModules.of(Application.class).verify();
    }
}
```

It lives in the module that contains all slices (`app`). It needs `spring-modulith-starter-test` and each slice's `allowedDependencies` declaration; without the declaration the test checks only cycles and internal packages.
