# s6: Cucumber acceptance tests, a journey across two slices and one slice's own features

Run on 2026-12-07, macOS, JDK 25.0.2, Docker 29.5.2. Question 12 added and run on 2026-12-08, same machine.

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

Added later, from the blueprint's SPEC section "Test kinds" (decision cucumber-isolation):
12. Does a Cucumber `@Before` hook keep scenarios apart when it first waits until every event publication is complete, then empties the slice tables and `event_publication`? In detail: (a) the wait uses Awaitility, and on a timeout the hook fails and names the open publications, also after a listener throws; (b) which tables are emptied, and which never are (Flyway's history tables, tables a migration fills); a table list from the catalogue, or Spring's `JdbcTestUtils`? (c) how publications that the last scenario leaves open are caught; (d) where the hook lives, so every slice and `app` can use it without breaking slice portability; (e) whether Spring Modulith 2.2's publication API can serve the "all complete" check instead of SQL; (f) no `@DirtiesContext`.

**Overall result: works with workarounds.** A slice without the Boot plugin needs the compiler flag `-parameters` when its controllers bind parameters by name (see 5). Events published while serving an HTTP request are not seen by `ApplicationEvents`; the journey checks Spring Modulith's publication record instead (see 7). A Cucumber hook in the shared test fixtures keeps scenarios apart: it waits for every event publication, then empties the tables the migrations did not fill (see 12).

## Research it comes from

R9, "Cucumber acceptance tests and `@DataJdbcTest` repository tests", `docs/research/r9-acceptance-and-data-tests.md` in the blueprint repository (private for now), researched 2026-12-05. The layout and the shared PostgreSQL come from S8 (`s8-slice-starts-alone`).

## Layout

| Module | Main | Test |
|---|---|---|
| `shared-schema` | `db/migration/__root` (the event table) | test fixtures: `TestDatabase` (a `@Bean @ServiceConnection` PostgreSQL 18 and the `TablesFilledByMigrations` snapshot bean), and the Cucumber hook `example.sharedschema.cucumber.ScenarioCleanup` |
| `checkout-api` | `OrderPlaced` | none |
| `checkout` | `Checkout`, `Order`, `OrdersController` (`POST /orders`, `GET /orders/{id}/total`), migrations (V2 fills `checkout_currency` with one row) | `TestCheckoutApplication`; Cucumber run `CheckoutFeaturesTest` with `features/checkout/place_order.feature` and glue `example.shop.checkout.acceptance` plus `example.sharedschema.cucumber`; `ScenarioCleanupFailureTest` (JUnit), which runs `cleanup-failure/cleanup_failures.feature` with glue `example.shop.checkout.cleanupfailure` (a listener that always throws, nested in its context configuration) through JUnit's `EngineTestKit` |
| `payment` | `PaymentListener` (`@ApplicationModuleListener`), `Charge`, migration | `TestPaymentApplication`, `PaymentModuleTest` (JUnit) |
| `app` | `ShopApplication` | Cucumber run `JourneyTest` with `features/journey/order_placed_and_paid.feature` and glue `example.shop.journey` plus `example.sharedschema.cucumber`; `ContextCounter`; `FullStartTest` (JUnit) |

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

After question 12 (2026-12-08; the scenarios now start with a step that counts leftover rows):

```
$ ./gradlew --no-daemon --project-dir s6-cucumber-journey check --rerun-tasks
PaymentModuleTest > orderPlacedLeadsToACharge(Scenario) PASSED
CheckoutFeaturesTest > Placing an order > An order can be read back with its total PASSED
CheckoutFeaturesTest > Placing an order > Another order is read back with its own total PASSED
JourneyTest > An order is placed and paid > Payment charges the order's total PASSED
JourneyTest > An order is placed and paid > Each order is charged once PASSED
FullStartTest > sharesTheJourneysContext() PASSED
FullStartTest > everySliceMigratedIntoTheSharedSchema() PASSED
MockedClockTest > anUnstubbedClockMockBreaksStoringAPublication() PASSED
ScenarioCleanupFailureTest > eachScenarioThatBreaksTheRulesFailsWithItsCause() PASSED
BUILD SUCCESSFUL in 26s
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

### 10. Keeping scenarios apart: unique data, and since question 12 a cleanup hook

Rows are not rolled back: the request runs on a server thread, outside any test transaction, and the listener runs asynchronously after commit. Every assertion is made for the order id the scenario created. The first run (2026-12-07) had no cleanup, and the second scenario passed with the first scenario's rows still in the tables. Since 2026-12-08 both Cucumber runs also use the cleanup hook of question 12.

### 11. One shared context: works

The journey and `FullStartTest` use the same annotations and the same `@MockitoBean`. Both import `ContextCounter`, which counts the contexts it is created in; the journey step and `FullStartTest.sharesTheJourneysContext` assert 1. Removing `@AutoConfigureRestTestClient` from `FullStartTest` makes a second context and fails that test. (That removal is a **manual try**, 2026-12-07; it cannot stay in CI.) The context cache DEBUG log showed one cache with one context and one miss (first run; **manual try**, read in the log, while `ContextCounter` is the check):

```
journey:       DefaultContextCache@7cfb255 size = 1, ... hitCount = 33, missCount = 1, failureCount = 0
FullStartTest: DefaultContextCache@7cfb255 size = 1, ... hitCount = 48, missCount = 1, failureCount = 0
```

### 12. A scenario cleanup hook: works

`ScenarioCleanup` in `shared-schema`'s test fixtures (package `example.sharedschema.cucumber`) holds two Cucumber hooks. `CheckoutFeaturesTest` and `JourneyTest` add that package to their glue. `@Before` waits for every event publication, then empties the tables. `@After` waits and checks the kept tables.

Each scenario now starts with a step that counts the rows left in the tables (`no order is left from an earlier scenario` in checkout, `no row is left from an earlier scenario` for `checkout_order`, `payment_charge` and `event_publication` in the journey). The second scenario of each run sees zero rows only because of the hook.

`ScenarioCleanupFailureTest` runs `cleanup-failure/cleanup_failures.feature` on its own through JUnit's `EngineTestKit`, against checkout alone plus `ThrowingListener`, an `@ApplicationModuleListener` that always throws, with a 2-second timeout. No `@Suite` selects that feature, so the other runs stay green. The test ties each failure to its scenario by the scenario's display name. Its three scenarios fail as follows (from the test's output):

```
A scenario that changes a table the migrations filled: [rows in checkout_currency, a table the migrations filled]
expected: 1
 but was: 2
A scenario that leaves a publication open: Assertion condition defined as a Lambda expression in example.sharedschema.cucumber.ScenarioCleanup [open event publications after the scenario]
Expecting empty but was: ["OrderPlaced[orderId=1, totalCents=990] -> example.shop.checkout.cleanupfailure.ThrowingListenerConfiguration$ThrowingListener.on(example.shop.checkout.OrderPlaced) (FAILED)"] within 2 seconds.
The scenario after the open publication: Assertion condition defined as a Lambda expression in example.sharedschema.cucumber.ScenarioCleanup [open event publications before the scenario]
Expecting empty but was: ["OrderPlaced[orderId=1, totalCents=990] -> example.shop.checkout.cleanupfailure.ThrowingListenerConfiguration$ThrowingListener.on(example.shop.checkout.OrderPlaced) (FAILED)"] within 2 seconds.
```

The tests were checked by breaking the hook, one change at a time, with `check --continue` (**manual try**, 2026-12-08; a broken hook cannot stay in CI). All rows were run on 2026-12-08 against the current code.

| Change | Fails |
|---|---|
| Hook package left out of both suites' glue | `CheckoutFeaturesTest > Another order is read back with its own total` and `JourneyTest > Each order is charged once`, both at the zero-row step |
| `@After` removed | `ScenarioCleanupFailureTest`: only the scenario after the open publication fails |
| The wait removed from `@Before` | `ScenarioCleanupFailureTest`: the scenario after the open publication fails "after", not "before" |
| Tables filled by migrations emptied too | Every scenario of `CheckoutFeaturesTest` and `JourneyTest`, at the `@After` row-count guard, and the kept-table step; and `ScenarioCleanupFailureTest`, at its currency assertion |
| Flyway history tables emptied, currencies kept | Every scenario of `CheckoutFeaturesTest` and `JourneyTest`, at the `@After` row-count guard, and the kept-table step in `Another order is read back with its own total` |
| `@After` row-count guard removed | `ScenarioCleanupFailureTest`: the currency scenario passes |


(a) **The wait, and a timeout that names the publications: works, CI-backed.** The wait is `Awaitility.await().atMost(timeout).untilAsserted(...)` with an AssertJ `isEmpty()` over the open publications. Each is written as `event -> listener (status)`. Awaitility puts AssertJ's message into its timeout error, so the hook builds no message of its own. The timeout is the property `scenario-cleanup.timeout`, 10 seconds unless set. A failed publication stays open: Spring Modulith 2.2 marks it `FAILED` and leaves its completion date empty. Nothing resubmits it during the wait (no resubmission is configured), so the wait times out. `ScenarioCleanupFailureTest` checks both messages above.

(b) **Which tables: works, CI-backed.**
- The list of tables comes from the catalogue: `pg_tables` in `current_schema()`.
- The keep set is every table holding rows right after migration: all Flyway history tables, and `checkout_currency` (checkout's `V2` fills it with `EUR`). `TestDatabase` creates the `TablesFilledByMigrations` bean, which records each such table with its row count. The bean takes the `JdbcTemplate`, and Spring Boot creates that only after Flyway has run.
- `@Before` runs one `TRUNCATE TABLE` over every other table. So it empties one slice's tables in checkout's run and all slices' tables in `app`, plus `event_publication`.
- The checkout step `the currencies and the migration history are still there` checks that the keep set holds `checkout_currency`, `flyway_schema_history` and `flyway_schema_history_checkout`. It checks that each kept table still has rows, and that `checkout_currency` still holds `EUR`.
- The `@After` guard fails a scenario that changes a kept table's row count, with the message "rows in <table>, a table the migrations filled". CI-backed: the first scenario of `ScenarioCleanupFailureTest` adds a currency and fails this way.
- The guard does not restore the table, so every later scenario in the run fails the same check. In `ScenarioCleanupFailureTest` the next two scenarios fail on the open publication first, because the wait runs before the count check. The guard compares row counts only.
- This holds because `TestDatabase` gives each context its own empty PostgreSQL. With a shared or reused database, one schema per slice, or rows written at startup after the snapshot, the list would be wrong.
- A `TRUNCATE` without `CASCADE` fails if a kept table references an emptied one (not tried).
- `TRUNCATE` keeps the identity counters, so ids keep growing across scenarios.

Spring's `JdbcTestUtils` cannot list tables. It has `countRowsInTable`, `countRowsInTableWhere`, `deleteFromTables`, `deleteFromTableWhere` and `dropTables` (**manual try**, 2026-12-08: read with `javap` in spring-test 7.1.0; a method that does not exist cannot be checked in CI). The hook uses `countRowsInTable`. It does not use `deleteFromTables`, which runs one `DELETE` per table in the given order. That breaks on a foreign key between two slice tables unless the order is right. One `TRUNCATE` over all the tables does not have that problem.

(c) **Publications the last scenario leaves open: caught by an `@After` hook; works, CI-backed.** A `@Before` hook alone never runs after the last scenario. The `@After` hook runs the same wait and fails the scenario that left the publication open, the last one included. In `ScenarioCleanupFailureTest` that scenario fails "after the scenario". The `@Before` wait still catches publications left by something that ran before the first scenario, and fails the next scenario "before the scenario"; for a JUnit test in the same context this follows from the same wait (not tried with a JUnit test). Spring Modulith also logs the open publications when the context shuts down (`Shutting down with the following publications left unfinished:`, then one line per publication). That is only a log line and fails nothing (**manual try**, 2026-12-08, seen in the build log; a log line cannot be asserted). Cucumber's static `@AfterAll` was not tried: it gets no Spring beans.

(d) **Where the hook lives: `shared-schema`'s test fixtures; works, CI-backed.** Every slice and `app` already take `TestDatabase` from there (S8's pattern). So the hook adds no new dependency to a slice: a slice moves with `shared-schema`, as before. The test fixtures gained `cucumber-java`, `spring-jdbc`, `spring-test`, `spring-modulith-events-core`, Awaitility and AssertJ, with versions from the Boot, Spring Modulith and Cucumber BOMs. A run opts in by naming `example.sharedschema.cucumber` in its glue. Both S6 runs do, and the first row of the table above shows that without it the zero-row steps fail.

(e) **Spring Modulith's API instead of SQL: works through the core package (CI-backed); the public API cannot do it (manual try).** The wait calls `EventPublicationRegistry.findIncompletePublications()`. That interface is in the package `org.springframework.modulith.events.core`, and the hook injects it directly. With the V2 table layout, the method returns rows with `COMPLETION_DATE IS NULL OR STATUS NOT IN ('COMPLETED', 'ABANDONED')`. So an abandoned publication does not hold the wait. The core package is a service provider interface, so it may change faster than the API package. The hook compiles only while the method exists. The hook needs the event registry; every S6 test context has it, because `shop.slice` adds `spring-modulith-starter-jdbc` to every test class path.

The public API package has no query for open publications (**manual try**, 2026-12-08: read in the 2.2.0 jars and sources; the absence of an API cannot be a CI check). `CompletedEventPublications` finds only completed ones. `IncompleteEventPublications` is `@Deprecated(since = "2.2", forRemoval = true)`, and it could only resubmit, never list. Its named successor `FailedEventPublications` can only resubmit and apply an abandon policy.

(f) **No `@DirtiesContext`: works.** No test uses it. The journey still runs in the one context it shares with `FullStartTest` (`ContextCounter` asserts 1, see 11). `ScenarioCleanupFailureTest` starts one more checkout context, with its own container, because of its imported listener and its timeout property.

**For the blueprint:** SPEC's cleanup rule holds with one addition. A table a migration fills holds reference data that no scenario writes to. The `@After` hook fails a scenario that changes its row count. The hook assumes the event registry is on in every test context.

## Surprises

- **A slice without the Boot plugin needs `-parameters`** for Spring MVC to bind parameters by name; the Boot plugin sets it only where it is applied (see 5).
- **Mocking `Clock` without stubbing breaks the event registry** (see 6; `MockedClockTest`).
- **`ApplicationEvents` cannot see events published while serving an HTTP request** (see 7).
- **Spring Modulith's public API cannot list open publications** in 2.2; the hook uses the registry from the core package (see 12e).
- **A failing listener's publication blocks the hook until the timeout**: it stays `FAILED`, with no completion date (see 12a).
- **`JdbcTestUtils` empties tables one `DELETE` at a time**, in the given order, so the hook uses one `TRUNCATE` instead (see 12b).
