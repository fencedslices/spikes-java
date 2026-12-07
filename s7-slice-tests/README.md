# s7: Slice tests inside the slice

Run on 2026-12-07, macOS, JDK 25.0.2, Docker 29.5.2.

## Question

Can every test that checks one slice's logic live inside the slice's own code, here under the slice's `src/test`, with a test-only `@SpringBootApplication`, so that the slice can be moved into another application of the same shape? Only cross-slice tests would stay in `app`.

## Research it comes from

R9, "Cucumber acceptance tests and `@DataJdbcTest` repository tests", `docs/research/r9-acceptance-and-data-tests.md` in fencedslices/blueprint, researched 2026-12-05.

## Layout

| Module | Main | Test |
|---|---|---|
| `checkout-api` | `example.shop.checkout.OrderPlaced` (a record) | none |
| `checkout` | aggregate `Order` (`checkout_order`), `OrderRepository`, `Checkout` (saves and publishes `OrderPlaced`), `db/migration/checkout/V1__checkout_order.sql` | `example.shop.CheckoutTestApplication`, `TestDatabase`, `CheckoutModuleTest`, `OrderRepositoryTest`, `PlainDataJdbcTest` |
| `payment` (depends on `checkout-api` only) | aggregate `Charge` (`payment_charge`), `ChargeRepository`, `PaymentListener` (`@ApplicationModuleListener`), `db/migration/payment/V1__payment_charge.sql` | `example.shop.PaymentTestApplication`, `TestDatabase`, `PaymentModuleTest`, `ChargeRepositoryTest` |
| `app` | `ShopApplication`, `spring.modulith.runtime.flyway-enabled=true` | `ModularityTest` (`verify()`), `FullStartTest` (full start, the S2 catalogue check, an order that reaches payment) |

The build is S1's: a `build-logic` included build with `shop.slice` and `shop.app`, and a version catalog. `shop.slice` gives every slice the test dependencies it needs to test itself. `shop.app` applies the Spring Boot plugin through `plugins { }` only (S1's review finding fixed). The Flyway setup is S2's: `spring-modulith-runtime` as runtime-only, `flyway-database-postgresql`, `db/migration/<slice>/`. Each slice's `src/test/resources/application.properties` repeats `spring.modulith.runtime.flyway-enabled=true` and turns on the `org.springframework.test.context.cache` DEBUG log. There is no event registry (`spring-modulith-starter-jdbc`), so no `event_publication` table and no `__root` folder.

`TestDatabase` is a `@TestConfiguration` with a `@Bean @ServiceConnection PostgreSQLContainer("postgres:18-alpine")`, imported with `@Import`. No `@Testcontainers`, no static `@Container`. Checkout, payment and `app` each have the same code in their own package, so no slice depends on another slice's code. Sharing it from a platform module's test fixtures is spike S8's question.

## The test-only application class

Spring Boot's test support searches upward from the test's package for the nearest `@SpringBootApplication` or `@SpringBootConfiguration` ([Detecting Test Configuration](https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html)). A slice has no application class of its own, so each slice has one in `src/test`, in the application's root package `example.shop`. Spring's own library modules do the same (**manual try**: read in their sources at Boot v4.2.0 and Modulith 2.2.0 on 2026-12-06; nothing in this build can check another project's sources): Boot's `spring-boot-data-jdbc-test` has a test-only `ExampleDataJdbcApplication`, and Modulith's `spring-modulith-events-jdbc` a test-only `TestApplication`.

It must be `@SpringBootApplication`, not the leaner `@SpringBootConfiguration`. **Manual try** (2026-12-06 and 2026-12-07, by swapping the annotation; a swapped annotation cannot stay in CI): swapping it breaks every checkout test, for two reasons: Modulith's `@ApplicationModuleTest` and `@ModuleSlicing` look for exactly this annotation (`ModuleTestExecution`, tag 2.2.0), and without `@EnableAutoConfiguration` Boot finds no base package for the repositories ("Unable to retrieve @EnableAutoConfiguration base packages"). Its component scan does not undo `@DataJdbcTest`'s slicing, because the scan carries `TypeExcludeFilter` and `@DataJdbcTest` turns its auto-configuration off. The same Boot docs page warns that an extra `@ComponentScan` on the class would undo the slicing (not tried here), so the classes stay bare. The class follows the slice's packages, not the host application: it stays where it is as long as the slice keeps its packages. Moving a slice into an application with another root package was not tried.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The blueprint's Java version |
| Spring Boot | 4.2.0 | Latest release on Maven Central, checked 2026-12-06 (`maven-metadata.xml`, last updated 2026-11-19) |
| Spring Modulith | 2.2.0 | Latest release on Maven Central, checked 2026-12-06 |
| Flyway | 12.11.0 | Managed by Spring Boot 4.2.0 |
| Testcontainers | 2.0.5 | Managed by Spring Boot 4.2.0 |
| JUnit Jupiter | 6.1.3 | Managed by Spring Boot 4.2.0 |
| PostgreSQL image | `postgres:18-alpine` | Flyway 12.11 warns on 19 (seen in S2) |

## Results

Statements of the form "fails once X is removed" or "also fails Y" below were checked by changing the code by hand during reviews (**manual try**, 2026-12-06 and 2026-12-07); such a change cannot stay in CI, so the tests that would fail are named instead.

```
$ ./gradlew --project-dir s7-slice-tests clean check --rerun-tasks
BUILD SUCCESSFUL in 25s
```

19 tests pass (re-run 2026-12-07); none is disabled. Modulith accepted the test-only application classes, so the fallback was not needed.

### 1. Modules seen from the test-only application, STANDALONE mode, Scenario: works

`CheckoutModuleTest.detectsOnlyCheckout` asserts exactly one module, `checkout`, and `verify()` passes. `PaymentModuleTest.detectsPaymentAndCheckoutMadeOfCheckoutApi` prints `ApplicationModules.of(PaymentTestApplication.class)`:

```
# Checkout
> Logical name: checkout
> Base package: example.shop.checkout
> Excluded packages: none
> Direct module dependencies: none
> Spring beans: none

# Payment
> Logical name: payment
> Base package: example.shop.payment
> Excluded packages: none
> Direct module dependencies:
  - checkout
> Spring beans:
  o ….ChargeRepository
  o ….PaymentListener
```

`checkout` is made of `checkout-api`'s `OrderPlaced` only; `verify()` passes. The test application classes are not modules: they sit in the base package `example.shop`.

The module tests log (**manual try**, 2026-12-06, read in the test log; no test asserts the mode, see below) `Bootstrapping @…ApplicationModuleTest for Payment in mode STANDALONE (class example.shop.PaymentTestApplication)…`. The `startsOnlyTheSlicesBeans` tests assert that the only `example.shop` beans are the slice's own: `checkoutTestApplication`, `checkout`, `orderRepository` (and `paymentTestApplication`, `paymentListener`, `chargeRepository`), plus `TestDatabase`. Within a slice's build nothing else is on the class path, so this is guaranteed by the build as much as by Modulith. The test does not guard the mode: with `mode = ALL_DEPENDENCIES` it still passes (**manual try**, 2026-12-06). With `testImplementation(project(":checkout"))` added to payment (**manual try**, 2026-12-06; the changed dependency cannot stay in CI, because it breaks the class-path tests), STANDALONE still kept checkout's beans out, and `@ModuleSlicing` kept checkout's tables out of payment's repository test.

`Scenario` runs in both slices. Checkout: `scenario.stimulate(() -> checkout.placeOrder(4250)).andWaitForEventOfType(OrderPlaced.class)`. Payment stands in for checkout: `scenario.publish(new OrderPlaced(7, 4250)).andWaitForStateChange(() -> charges.findByOrderId(7))`, which waits until the `@ApplicationModuleListener` has stored the charge. A `Scenario` stimulus runs in its own transaction and commits; nothing rolls it back (read in Modulith's reference and research note R9; not tried here). That is harmless here because each context starts its own container. Once a container is shared, the test needs cleanup (for example `andCleanup(…)`).

### 2. `@DataJdbcTest` in the slice: works

(a) Flyway runs only the slice's folder, into the slice's history table:

```
S7 checkout @ModuleSlicing: [checkout_order, flyway_schema_history_checkout] [1 checkout order]
S7 payment @ModuleSlicing: [flyway_schema_history_payment, payment_charge]
```

(b) `@ModuleSlicing` is not needed for Flyway. `spring-modulith-runtime` lists (**manual try**: read in the jar on 2026-12-06; the effect is asserted by `PlainDataJdbcTest`) `SpringModulithRuntimeAutoConfiguration` in `META-INF/spring/org.springframework.boot.data.jdbc.test.autoconfigure.AutoConfigureDataJdbc.imports`, so a plain `@DataJdbcTest` gets Modulith's Flyway strategy too. `PlainDataJdbcTest` asserts the same tables and history as `OrderRepositoryTest`. What `@ModuleSlicing` adds is the module context: it logs the same `Bootstrapping … for Checkout in mode STANDALONE` line (**manual try**, 2026-12-06, read in the test log; not asserted), registers a `ModuleTestExecution` bean (asserted, see 4), and limits scanning and migrations to the module. With only one slice on the class path that changes no beans or tables; it starts to matter once another slice's code is on the class path.

(c) Not needed: Modulith's strategy ran. The slice histories have no `0 << Flyway Baseline >>` row, because each slice's Flyway meets an empty schema (`All configured schemas are empty; a baseline marker will not be added`). In the full app the rows differ (see 7).

### 3. Each slice's test build sees only itself and API modules: works

```
$ ./gradlew -q --project-dir s7-slice-tests :payment:dependencies --configuration testRuntimeClasspath | grep "\+--- project"
+--- project ':checkout-api'
$ ./gradlew -q --project-dir s7-slice-tests :checkout:dependencies --configuration testRuntimeClasspath | grep "\+--- project"
+--- project ':checkout-api'
```

No `:app`, and payment has no `:checkout`. Since 2026-12-07 tests check this too: `PaymentModuleTest.classPathHoldsCheckoutsApiButNotItsImplementation` finds `OrderPlaced` but not `Checkout` on payment's test class path, and `CheckoutModuleTest.classPathHoldsNoOtherSlice` finds no payment class on checkout's.

### 4. `@ModuleSlicing` with `DataJdbcTypeExcludeFilter`: works, half of it observed

`OrderRepositoryTest.dataJdbcFilterStillExcludesTheService` finds `OrderRepository` and no `Checkout` (`@Service`), and `ChargeRepositoryTest` finds no `PaymentListener` (`@Component`). So `@ModuleSlicing` does not undo the DataJdbc filter. Both tests also assert that one `ModuleTestExecution` bean exists, which fails once `@ModuleSlicing` is removed. The module filter's own exclusion cannot be seen here: a slice's build holds only that slice, so there is nothing for it to leave out.

### 5. A slice's test shows that no other slice's table exists: works, without naming one

`ChargeRepositoryTest.onlyPaymentsSchemaAndRepository` asserts payment's complete table list: exactly `flyway_schema_history_payment` and `payment_charge`. Any other slice's table would fail it, and payment never names another slice's table. That no tables are shared and no foreign key crosses slices is a cross-slice rule, checked in `app`.

### 6. `@ServiceConnection` with the default replace, Flyway order, rollback: works

`@AutoConfigureTestDatabase.replace()` defaults to `NON_TEST` in Boot 4.2.0 (**manual try**: read with `javap` on 2026-12-06; the effect is asserted, as `SELECT version()` below shows the container's data source is kept). The container's data source is kept: `SELECT version()` starts with `PostgreSQL 18`. Flyway runs before the repositories are used; the repository saves into the migrated table. The test runs in a transaction flagged for rollback, and an `@AfterTransaction` method asserts `checkout_order` is empty afterwards.

### 7. Test application out of jars and out of `app`; contexts per slice: works

`./gradlew --project-dir s7-slice-tests :checkout:jar :payment:jar`, then:

```
$ unzip -Z1 s7-slice-tests/checkout/build/libs/checkout.jar | grep -v '/$'
META-INF/MANIFEST.MF
example/shop/checkout/Checkout.class
example/shop/checkout/Order.class
example/shop/checkout/OrderRepository.class
db/migration/checkout/V1__checkout_order.sql
$ unzip -Z1 s7-slice-tests/payment/build/libs/payment.jar | grep -v '/$'
META-INF/MANIFEST.MF
example/shop/payment/Charge.class
example/shop/payment/ChargeRepository.class
example/shop/payment/PaymentListener.class
db/migration/payment/V1__payment_charge.sql
```

No test application class. Since 2026-12-07 `JarContentsTest` in `app` asserts exactly these entries for both jars, as `app` gets them on its class path; it is skipped where an IDE puts class folders instead of jars on the class path. `ModularityTest` is a second guard: moving a test application to main sources fails it, and also fails `FullStartTest` with "Found multiple @SpringBootConfiguration". `ModularityTest` in `app` asserts that neither `CheckoutTestApplication` nor `PaymentTestApplication` is on `app`'s class path, finds exactly `checkout` and `payment`, and `verify()` passes.

Contexts, from the cache DEBUG log and Boot's `Started … in` lines (the three test tasks ran in parallel). **Manual try** (2026-12-06), read from the logs; the counts and times are not asserted, because they describe cost, not behaviour:

| Slice | Contexts | Started in |
|---|---|---|
| checkout | 3 (`size = 3, missCount = 3, failureCount = 0`) | `CheckoutModuleTest` 3.995 s, `OrderRepositoryTest` 1.509 s, `PlainDataJdbcTest` 1.163 s |
| payment | 2 (`size = 2, missCount = 2, failureCount = 0`) | `ChargeRepositoryTest` 3.925 s, `PaymentModuleTest` 1.686 s |
| app | 1 | `FullStartTest` 5.265 s |

Each context has its own container; the first one in a JVM also pays for Testcontainers' start-up. A `@DataJdbcTest` with `@ModuleSlicing` and an `@ApplicationModuleTest` of the same module do not share a context.

The full start in `app`:

```
S7 app: [checkout_order, flyway_schema_history_checkout, flyway_schema_history_payment, payment_charge] [1 checkout order] [0 << Flyway Baseline >>, 1 payment charge]
```

`FullStartTest` also runs the S2 catalogue check (no violations; a cross-slice foreign key and an unprefixed table created in a rolled-back transaction are both caught), and places an order that reaches `payment_charge`.

## Surprises

- **Baseline rows differ between slice tests and the full app.** With no `__root` migrations, nothing runs before the first module. In the app, `checkout` (first; the reference says modules run in dependency order, and payment depends on checkout) meets an empty schema and gets no baseline row; `payment` meets a non-empty schema and gets `0 << Flyway Baseline >>`. In the slice tests neither has one. The expectation that the full app always has a baseline row holds only for modules after the first. A history check written for the app does not carry over to a slice test.
- **No `flyway_schema_history` for `__root`** when there is no `db/migration/__root` folder. `FullStartTest`'s exact table list asserts it. The reason is a guess (**manual try**, 2026-12-06): `spring-modulith-runtime` has a `HasMigrationFiles` filter, which seems to skip it; not looked into further.
