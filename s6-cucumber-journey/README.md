# s6: Cucumber acceptance tests, a journey across two slices and one slice's own features

Run on 2026-12-07, macOS, JDK 25.0.2, Docker 29.5.2.

## Question

Can acceptance tests be written as Cucumber features on Spring Boot 4.2 and Spring Modulith 2.2: one journey across slices against the whole application, and one slice's own features against that slice started alone?

Sub-questions, from research note R9:
1. Do `cucumber-bom` 8.1.0, JUnit 6.1.3 and Boot 4.2.0 run under Gradle 9.9.3? (R9 also asked about Gradle's resource-based test discovery.)
2. Do two Cucumber runs, each with its own `@Suite` class and glue package (the journey in `app`, checkout's features in checkout), work, and does Gradle run both, next to plain JUnit tests?
3. Can the `@CucumberContextConfiguration` class carry `@SpringBootTest` and `@Import` of the `@ServiceConnection` container configuration?
4. Does cucumber-spring 8.1.0 work with Spring 7.1.0, without linkage errors?
5. Do steps drive the application over HTTP with `RestTestClient` on a random port?
6. Does `@MockitoBean` on the Cucumber configuration class work?
7. Can events be checked with Spring's `@RecordApplicationEvents` / `ApplicationEvents` per scenario?
8. Can a slice started alone, as in S8, serve as the context for the slice's features?
9. Do async Modulith listeners complete within an Awaitility wait?
10. How are scenarios kept apart, given that async listeners cannot be rolled back?
11. Do the journey scenarios and `app`'s JUnit test with the same configuration share one Spring context?

**Overall result: works with workarounds.** A slice without the Boot plugin needs the compiler flag `-parameters` when its controllers bind parameters by name (see 5). Events published while serving an HTTP request are not seen by `ApplicationEvents`; the journey checks Spring Modulith's publication record instead (see 7).

## Research it comes from

R9, "Cucumber acceptance tests and `@DataJdbcTest` repository tests", `docs/research/r9-acceptance-and-data-tests.md` in the blueprint repository (private for now), researched 2026-12-05. The layout and the shared PostgreSQL come from S8 (`s8-slice-starts-alone`).

## Layout

| Module | Main | Test |
|---|---|---|
| `shared-schema` | `db/migration/__root` (the event table) | test fixtures: `TestDatabase`, a `@Bean @ServiceConnection` PostgreSQL 18 |
| `checkout-api` | `OrderPlaced` | none |
| `checkout` | `Checkout`, `Order`, `OrdersController` (`POST /orders`, `GET /orders/{id}/total`), migration | `TestCheckoutApplication`; Cucumber run `CheckoutFeaturesTest` with `features/checkout/place_order.feature` and glue `example.shop.checkout.acceptance` |
| `payment` | `PaymentListener` (`@ApplicationModuleListener`), `Charge`, migration | `TestPaymentApplication`, `PaymentModuleTest` (JUnit) |
| `app` | `ShopApplication` | Cucumber run `JourneyTest` with `features/journey/order_placed_and_paid.feature` and glue `example.shop.journey`; `ContextCounter`; `FullStartTest` (JUnit) |

Unlike S8, checkout does not apply the Boot plugin here (S8's `shop.slice-boot` is left out, and so is the `runAlone` task S8 tried); every slice uses `shop.slice`. `shop.slice` gives every module the Cucumber test kit: `cucumber-bom`, `cucumber-java`, `cucumber-spring`, `cucumber-junit-platform-engine`, `junit-platform-suite`, `spring-boot-resttestclient` and `spring-boot-starter-webmvc-test`. Each run is a `@Suite` class with `@IncludeEngines("cucumber")`, `@SelectClasspathResource` and the glue package as a `@ConfigurationParameter`.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The blueprint's Java version |
| Spring Boot | 4.2.0 | Latest release on Maven Central, checked 2026-12-07 |
| Spring Modulith | 2.2.0 | Latest release on Maven Central, checked 2026-12-07 |
| Cucumber (`cucumber-bom`) | 8.1.0 | Latest release on Maven Central, checked 2026-12-07; the first line on JUnit Platform 6. Boot does not manage it |
| JUnit | 6.1.3 | Managed by Spring Boot 4.2.0 (`junit-jupiter.version`) |
| Awaitility | 4.3.0 | Managed by Spring Boot 4.2.0 (4.4.0 exists) |
| Testcontainers, Flyway | 2.0.5, 12.11.0 | Managed by Spring Boot 4.2.0 |
| PostgreSQL image | `postgres:18-alpine` | Flyway 12.11 warns on 19 (seen in S2) |

## Results

```
$ ./gradlew --project-dir s6-cucumber-journey check
CheckoutFeaturesTest > Placing an order > An order can be read back with its total PASSED
CheckoutFeaturesTest > Placing an order > Another order is read back with its own total PASSED
PaymentModuleTest > orderPlacedLeadsToACharge(Scenario) PASSED
JourneyTest > An order is placed and paid > Payment charges the order's total PASSED
JourneyTest > An order is placed and paid > Each order is charged once PASSED
FullStartTest > sharesTheJourneysContext() PASSED
FullStartTest > everySliceMigratedIntoTheSharedSchema() PASSED
MockedClockTest > anUnstubbedClockMockBreaksStoringAPublication() PASSED
BUILD SUCCESSFUL in 53s
```

### 1. Versions under Gradle: works

**Manual try** (2026-12-07) for the resolved versions, read from `./gradlew :app:dependencies --configuration testRuntimeClasspath`; the build pins them through `cucumber-bom` and Boot's BOM, so CI uses the same ones. It resolves `cucumber-core`, `cucumber-java`, `cucumber-spring` and `cucumber-junit-platform-engine` at 8.1.0, and `junit-platform-engine` at 6.1.3. The runs use `@Suite` with `@SelectClasspathResource`; Gradle's resource-based test discovery was not tried.

### 2. Two Cucumber runs next to JUnit tests: works

Gradle's `test` task (`useJUnitPlatform()`) runs the suite engine, the Cucumber engine and Jupiter together. Each scenario is reported as `<Suite> > <Feature> > <Scenario>` (output above). Running from an IDE was not tried.

### 3. Context configuration with the container: works

`JourneyConfiguration` carries `@CucumberContextConfiguration`, `@SpringBootTest(webEnvironment = RANDOM_PORT)`, `@AutoConfigureRestTestClient` and `@Import(TestDatabase.class)`; the container starts with the context. Whether a `@Testcontainers` annotation would do nothing under the Cucumber engine was not tried, because the container is a Spring bean.

### 4. cucumber-spring 8.1.0 with Spring 7.1.0: works

No linkage errors (`NoSuchMethodError`, `NoClassDefFoundError`): such an error would fail the Cucumber runs in CI. Context pausing effects, which R9 also asked about, were not looked into.

### 5. HTTP with `RestTestClient`: works with a workaround

The steps post to `/orders` and read `/orders/{id}/total` with `RestTestClient` from `@AutoConfigureRestTestClient` (package `org.springframework.boot.resttestclient.autoconfigure`). The first run answered `500`: `IllegalArgumentException: Name for argument of type [long] not specified, and parameter name information not available via reflection. Ensure that the compiler uses the '-parameters' flag.` The Spring Boot Gradle plugin adds `-parameters` to every `JavaCompile` task of the module that applies it, and checkout here does not apply it (in S8 it did, through `shop.slice-boot`). `shop.slice` now adds `-parameters` to every `JavaCompile` task. It is needed only for parameters bound by name, such as an unnamed `@PathVariable` or `@RequestParam`. Only checkout's features guard it: without the flag both checkout scenarios fail with this error, while the journey, which never calls that endpoint, still passes.

### 6. `@MockitoBean` on the configuration class: works

`JourneyConfiguration` declares `@MockitoBean PaymentProvider` (a test-only interface), and the step checks that the injected bean is a Mockito mock.

The first try mocked `java.time.Clock`, and every `POST /orders` then failed with `IllegalArgumentException: Publication date must not be null!`. Spring Modulith's publication registry takes its time from the `Clock` bean, and an unstubbed mock returns `null`. So a test must not mock `Clock` without stubbing it, once the registry is on. `MockedClockTest` pins this without starting the application: a `DefaultEventPublicationRegistry` with an unstubbed `Clock` mock fails to store a publication with exactly this message. The journey's `POST /orders` failure is a **manual try** (2026-12-07); a test with a mocked `Clock` in `app`'s context would start a third application context. Spring Modulith 2.2.0's `EventPublicationConfiguration` takes the `Clock` bean if there is one, and falls back to `Clock.systemUTC()`.

### 7. Events with `ApplicationEvents`: works, but only on the test's own thread

`@RecordApplicationEvents` works under cucumber-spring and is reset per scenario. But the journey's `OrderPlaced` is published on the server's request thread (`RANDOM_PORT`), and `ApplicationEvents` records only the test thread and threads it starts (an `InheritableThreadLocal` in Spring's `ApplicationEventsHolder`); the server's threads are not among them. A first trial step that also called `Checkout.placeOrder` directly showed this (**manual try**, 2026-12-07; the journey now asserts the same, see below):

```
OrderPlaced events recorded in this scenario: []
after a call on the step's own thread: [OrderPlaced[orderId=2, totalCents=1]] direct=2
OrderPlaced events recorded in this scenario: []
after a call on the step's own thread: [OrderPlaced[orderId=4, totalCents=1]] direct=4
```

The second scenario saw only its own event, so recording is per scenario. The journey now asserts all three: `ApplicationEvents` holds no `OrderPlaced` from the HTTP call; Spring Modulith's own record, the `event_publication` row for that order id, has a completion date; and an order placed on the step's own thread is the only event recorded in that scenario.

### 8. Checkout's features against checkout alone: works

`CheckoutFeaturesConfiguration` has no `classes`: `@SpringBootTest` finds `TestCheckoutApplication`, which imports the container (as in S8). Both scenarios pass. Using `@ApplicationModuleTest` as the context instead was not tried.

### 9. Async listeners within Awaitility: works

The step "payment charges … for that order" waits up to 10 seconds with Awaitility until `payment_charge` has the row. No scenario-scoped bean is used: the steps keep the order id in a field, and Cucumber makes a new steps object per scenario. Whether a `@ScenarioScope` bean needs `proxyMode = NO` inside the Awaitility poll was not tried.

### 10. Keeping scenarios apart: unique data, no cleanup

Rows are not rolled back: the request runs on a server thread, outside any test transaction, and the listener runs asynchronously after commit. Every assertion is made for the order id the scenario created, so the second scenario passes with the first scenario's rows still in the tables. Truncating tables between scenarios was not tried. Which way the blueprint takes is the owner's decision.

### 11. One shared context: works

The journey and `FullStartTest` use the same annotations and the same `@MockitoBean`. Both import `ContextCounter`, which counts the contexts it is created in; the journey step and `FullStartTest.sharesTheJourneysContext` assert 1. Removing `@AutoConfigureRestTestClient` from `FullStartTest` makes a second context and fails that test. (That removal is a **manual try**, 2026-12-07; it cannot stay in CI.) The context cache DEBUG log showed one cache with one context and one miss (first run; **manual try**, read in the log, while `ContextCounter` is the check):

```
journey:       DefaultContextCache@7cfb255 size = 1, ... hitCount = 33, missCount = 1, failureCount = 0
FullStartTest: DefaultContextCache@7cfb255 size = 1, ... hitCount = 48, missCount = 1, failureCount = 0
```

## Surprises

- **A slice without the Boot plugin needs `-parameters`** for Spring MVC to bind parameters by name; the Boot plugin sets it only where it is applied (see 5).
- **Mocking `Clock` without stubbing breaks the event registry** (see 6; `MockedClockTest`).
- **`ApplicationEvents` cannot see events published while serving an HTTP request** (see 7).
