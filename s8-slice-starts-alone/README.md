# s8: A slice starts alone, with its own configuration

Run on 2026-12-07, macOS, JDK 25.0.2, Docker 29.5.2. Re-run the same day after review, adding a CI test for starting alone. Re-run 2026-12-08, adding question 7 (data tests).

## Question

Can a slice be started on its own, as a running application, and bring its own configuration, while the full application still starts all slices together? The slice's tests already live inside the slice (spike `s7-slice-tests`); this spike adds starting it.

Sub-questions:
1. Does `./gradlew :checkout:bootTestRun` start checkout's test-only application class? Does a plain `JavaExec` task, without the Boot plugin in the slice, do the same for payment?
2. With the Boot plugin in a slice, does the build fail on `bootJar`, which has no main class? Does turning `bootJar` off fix it, and does `app` still get the slice's jar?
3. Where does `event_publication` come from when payment starts alone? Does Flyway find `classpath:db/migration/__root` inside another jar, the `shared-schema` module?
4. Does checkout's `checkout.yml`, imported with `spring.config.import`, load? Inside `app`, which value wins when `app` sets the same key?
5. Does `app`'s class path stay free of slices' `application.*` files?
6. Does `app`'s `verify()` still see exactly `checkout` and `payment`, with `shared-schema`'s classes outside module detection?
7. Does a plain `@DataJdbcTest` in a slice run `shared-schema`'s `__root` migration with the slice's own, with the JDBC event registry on its class path? Which history tables does it write, and which tables does it see? Does the event registry's schema switch matter there?

**Overall result: works with a workaround.** An imported file overrides the file that imports it (see 4), so the application's own values go into a later document of its `application.yml`. A plain data test runs `__root` with the slice's own migrations and needs nothing extra (see 7).

## Research it comes from

R10, "Slices with their own configuration, startable alone", `docs/research/r10-startable-slices.md` in the blueprint repository (private for now), researched 2026-12-05. It builds on S7 (research R9). Question 7 comes from the blueprint's SPEC, iteration 2 (2026-12-08). S7's data tests had no event registry and no `__root`.

## Layout

| Module | Main | Test |
|---|---|---|
| `shared-schema` (plain `java-library` and `java-test-fixtures`, not a slice) | `db/migration/__root/V1__event_publication.sql`; its Java package `example.sharedschema` is outside `example.shop` | test fixtures: `example.sharedschema.TestDatabase`, a `@Configuration` with a `@Bean @ServiceConnection PostgreSQLContainer("postgres:18-alpine")` |
| `checkout-api` | `OrderPlaced` | none |
| `checkout` (`shop.slice-boot`) | `Checkout`, `Order`, `CheckoutProperties` (`shop.checkout.max-items`, default 50 in code), `checkout.yml` (`spring.jdbc.template.max-rows: 500`), migration | `TestCheckoutApplication`, `application.yml` importing `checkout.yml`, `CheckoutModuleTest`, `OrderDataTest` |
| `payment` (`shop.slice`) | `PaymentListener`, `Charge`, migration | `TestPaymentApplication`, `application.yml`, `PaymentModuleTest`, `StartsAloneTest`, `ChargeDataTest`, `SchemaInitializationOnDataTest` |
| `app` | `ShopApplication`, `application.yml` importing `checkout.yml` | `ModularityTest`, `FullStartTest` |

Each test application class is a bare `@SpringBootApplication` with `@Import(TestDatabase.class)` from `shared-schema`'s test fixtures, so tests and the started slice get the same container. All `application.yml` files set `spring.modulith.runtime.flyway-enabled=true` and `spring.modulith.events.jdbc.schema-initialization.enabled=false`.

The build is S1's, with two additions: the `shared-schema` module, and a third convention plugin `shop.slice-boot` (see 1). That makes 11 Kotlin build files. `shop.slice` gives every slice `spring-boot-starter-data-jdbc-test` for its data tests; payment also gets `spring-modulith-events-core` in its tests, to look up `EventPublicationRepository`. `shop.slice` registers `runAlone` only in a project that has a test application class.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The blueprint's Java version |
| Spring Boot | 4.2.0 | Latest release on Maven Central, checked 2026-12-07 |
| Spring Modulith | 2.2.0 | Latest release on Maven Central, checked 2026-12-07 |
| Flyway, Testcontainers | 12.11.0, 2.0.5 | Managed by Spring Boot 4.2.0 |
| PostgreSQL image | `postgres:18-alpine` | Flyway 12.11 warns on 19 (seen in S2) |

## Results

```
$ ./gradlew --project-dir s8-slice-starts-alone clean check
BUILD SUCCESSFUL in 20s
```

18 tests pass (2026-12-08); none is disabled.

### 1. Starting a slice alone: works, both ways

**`bootTestRun` (checkout).** A slice cannot apply `id("org.springframework.boot")` without a version (the same error as S1: `Plugin [id: 'org.springframework.boot'] was not found`). So the Boot plugin comes in through a third convention plugin, `shop.slice-boot`, which applies `shop.slice` and the Boot plugin and sets `bootTestRun.mainClass` to `example.shop.Test<Slice>Application`.

```
$ ./gradlew --project-dir s8-slice-starts-alone :checkout:bootTestRun
> Task :checkout:bootTestRun
Creating container for image: postgres:18-alpine
Migrating schema "public" to version "1 - event publication"
Creating Schema History table "public"."flyway_schema_history_checkout" with baseline ...
Migrating schema "public" to version "1 - checkout order"
Started TestCheckoutApplication in 3.597 seconds (process running for 3.777)
```

**Plain `JavaExec` (payment).** `shop.slice` registers `runAlone`, a `JavaExec` on the test runtime class path with the same main class and the Java toolchain. Payment has no Boot plugin:

```
$ ./gradlew --project-dir s8-slice-starts-alone :payment:runAlone
> Task :payment:runAlone
Migrating schema "public" to version "1 - event publication"
Migrating schema "public" to version "1 - payment charge"
Started TestPaymentApplication in 7.116 seconds (process running for 7.456)
```

Both were stopped by hand after the `Started` line (**manual try**, 2026-12-07). Since then `StartsAloneTest` in payment checks the plain start in CI: it runs `TestPaymentApplication`'s `main` in a JVM of its own, on payment's test class path, as `runAlone` does, and expects the two migrations, `Started TestPaymentApplication` and exit code 0 within 60 seconds. To let the JVM exit by itself, it passes `--spring.modulith.moments.enabled=false` and `--spring.task.execution.pool.keep-alive=1s` (the two threads S1 found). `bootTestRun` stays a **manual try**: running a Gradle task from a test would start a second Gradle build inside the first.

The PostgreSQL container comes in through `@Import(TestDatabase.class)` on each test application class, from `shared-schema`'s test fixtures, both in tests and when the slice is started. Removing the `@Import` makes that slice's tests fail (**manual try**, 2026-12-07 in a review; a removed import cannot stay in CI).

### 2. `bootJar` in a slice: fails without a main class; turning it off works

With `bootJar` left on in `shop.slice-boot` (CI guards this: `check` depends on `assemble`, see below):

```
$ ./gradlew --project-dir s8-slice-starts-alone :checkout:assemble
> Task :checkout:bootJar FAILED
Main class name has not been configured and it could not be resolved from classpath .../checkout/build/classes/java/main:.../checkout/build/resources/main
```

`tasks.named<BootJar>("bootJar") { enabled = false }` (and the same for `bootBuildImage`) fixes it. `shop.slice-boot` also makes `check` depend on `assemble`, so CI fails if `bootJar` is switched back on. The Boot plugin gives the slice's plain jar the `plain` classifier, and `app` packages it under that name:

```
$ unzip -Z1 s8-slice-starts-alone/app/build/libs/app.jar | grep BOOT-INF/lib/ | grep -E 'checkout|payment|shared'
BOOT-INF/lib/checkout-plain.jar
BOOT-INF/lib/payment.jar
BOOT-INF/lib/shared-schema.jar
BOOT-INF/lib/checkout-api.jar
```

### 3. `event_publication` from another jar: works

`__root` lives only in `shared-schema`'s main resources. Flyway finds `classpath:db/migration/__root` inside `shared-schema.jar`, in payment's tests, in `runAlone` (log in 1) and in the full application. `PaymentModuleTest` publishes `OrderPlaced` with `Scenario.publish`, waits until payment's listener stored the charge, and then asserts:

```
payment alone: root history [1 event publication], completed publications 1
```

The fallbacks R10 planned (a test copy of `__root` in the test fixtures, or in the slice) were not needed.

The shared table meets S7's catalogue rule, under which every table must carry a slice prefix. `event_publication` has none, so it is allowed by name, like `flyway_schema_history`, as S2 did. `FullStartTest.everyTableBelongsToASliceOrToTheSharedEventTable` asserts that every other table carries a slice prefix, that `event_publication` exists, and that no foreign key crosses slices.

One blind spot: `app`'s tests get `shared-schema` through its test fixtures anyway, so they would pass even if `app` lost its own dependency on it, and production would start without `event_publication`. `ModularityTest.thePackagedApplicationCarriesSharedSchema` therefore opens the built `app.jar` and asserts `BOOT-INF/lib/shared-schema.jar`; removing the dependency fails it.

### 4. Configuration import: loads; but the imported file wins

Checkout's test `application.yml` imports `checkout.yml` (500) and sets `max-rows: 100` in the same document. `CheckoutModuleTest.theImportedFileOverridesTheImportingDocument` asserts 500, so the import wins, and that `CheckoutProperties.maxItems()` is 50, the default in code.

**Surprise.** In `app`, the first try (**manual try**, 2026-12-07; the same-document case is asserted in checkout's test below) also put `spring.jdbc.template.max-rows: 1000` in the same document as the import. `FullStartTest` then failed: `expected: 1000 but was: 500`. Spring Boot's reference says so: "Values from the imported `dev.properties` will take precedence over the file that triggered the import" ([External Configuration, Importing Additional Data](https://docs.spring.io/spring-boot/reference/features/external-config.html)). R10 expected the opposite. The same page says later documents in a multi-document file override earlier ones, so `app`'s `application.yml` now has the import in the first document and its own value in a second one after `---`. `FullStartTest.theApplicationsValueWinsOverTheImportedFile` passes with 1000.

### 5. No slice `application.*` on `app`'s class path: works

`ModularityTest.onlyTheApplicationsOwnApplicationFiles` asks the class loader for `application.yml`, `application.yaml` and `application.properties`, and finds exactly one:

```
application files on app's test class path: [file:.../app/build/resources/main/application.yml]
```

The slices' `application.yml` files are in `src/test/resources` and never reach `app`.

### 6. Modules: works

`ModularityTest.verifies` finds exactly `checkout` and `payment`, no test application class, and `verify()` passes. `PaymentModuleTest` finds `checkout` (made of `checkout-api`) and `payment`. `example.sharedschema` is outside `example.shop`, so it is never a module.

### 7. A plain `@DataJdbcTest` with the shared event table: works, without the event registry

`ChargeDataTest` (payment) and `OrderDataTest` (checkout) are plain `@DataJdbcTest` classes: no `@Import`, no `@ModuleSlicing`, no extra properties. They find the slice's `Test<Slice>Application`, which brings the container, and use the slice's test `application.yml`.

**Migrations and history tables.** Flyway runs `__root` from `shared-schema.jar` into `flyway_schema_history`, then the slice's own folder into `flyway_schema_history_<slice>`. The `runsTheRootAndThe…MigrationsIntoTheirOwnHistories` tests assert both histories exactly:

```
payment data test: root history [1 event publication], payment history [0 << Flyway Baseline >>, 1 payment charge]
checkout data test: root history [1 event publication], checkout history [0 << Flyway Baseline >>, 1 checkout order]
```

The slice history starts with a baseline row, unlike S7's data tests: `__root` runs first, so the slice's Flyway meets a schema that is not empty and writes a baseline marker before its own `V1`. The data test gets Modulith's Flyway strategy because `spring-modulith-runtime` lists `SpringModulithRuntimeAutoConfiguration` in `META-INF/spring/org.springframework.boot.data.jdbc.test.autoconfigure.AutoConfigureDataJdbc.imports` (**manual try**, 2026-12-08, read in the 2.2.0 jar as in S7). The history above shows the effect.

**Tables the data test sees.** The `seesTheEventTableAnd…TablesOnly` tests assert the complete list of tables in `public`:

```
payment data test: tables [event_publication, flyway_schema_history, flyway_schema_history_payment, payment_charge]
checkout data test: tables [checkout_order, event_publication, flyway_schema_history, flyway_schema_history_checkout]
```

So `event_publication` exists in the data test, and no other slice's table does (no other slice's migrations are on the slice's test class path).

**The registry's own schema script.** Of the Spring Modulith 2.2.0 jars, only `spring-modulith-runtime` adds to a data test's imports (`SpringModulithRuntimeAutoConfiguration`). The registry and its schema script (the `databaseSchemaInitializer` bean) come from `JdbcEventPublicationAutoConfiguration`. That class is listed only in `spring-modulith-events-jdbc`'s `AutoConfiguration.imports`, which a data test does not read (**manual try**, 2026-12-08, read in the jars). A test cannot check which file lists a class without parsing jars, so the tests below check the effect. Three tests back this:

- `ChargeDataTest.startsWithoutTheEventRegistryOrItsSchemaScript`: no `EventPublicationRepository` bean and no `databaseSchemaInitializer` bean.
- `SchemaInitializationOnDataTest` does the same with the switch set to `true`, and still finds neither. In a data test the switch makes no difference; `event_publication` comes from `__root` alone.
- `PaymentModuleTest.startsTheEventRegistryWithoutItsSchemaScript`: where the registry does start (a module test, as in the running slice), an `EventPublicationRepository` bean exists and `databaseSchemaInitializer` does not, so the switch set to `false` keeps the script off.

**Each check fails when its condition breaks** (**manual try**, 2026-12-08; each change was undone, so it cannot stay in CI):

| Change | Fails |
|---|---|
| `__root` renamed to `root` in `shared-schema` | both slices' history and table tests |
| a second migration added to `payment` (and, separately, to `checkout`) | that slice's history and table tests |
| `EventPublicationAutoConfiguration`, `JdbcEventPublicationAutoConfiguration` and `JacksonEventSerializationConfiguration` listed in a test-only `META-INF/spring/…AutoConfigureDataJdbc.imports` in payment | `ChargeDataTest.startsWithoutTheEventRegistryOrItsSchemaScript`: `Expecting empty but was: {"jdbcEventPublicationRepository"=…}`. `SchemaInitializationOnDataTest`, which sets the switch to `true` in the class, fails first with `Expecting value to be false but was true` |
| `schema-initialization.enabled: true` in payment's `application.yml` | `PaymentModuleTest.startsTheEventRegistryWithoutItsSchemaScript` (`Expecting value to be false but was true`); the data tests still pass |
| the same imports file as above, plus `schema-initialization.enabled: true` in payment's `application.yml` | both `startsWithoutTheEventRegistryOrItsSchemaScript` tests, on their first assertion, `databaseSchemaInitializer`: `Expecting value to be false but was true` |
| `JdbcEventPublicationAutoConfiguration` excluded in payment's `application.yml` | `PaymentModuleTest` cannot start its context. The registry check fails as an error, not as an assertion, and `handledEventIsRecordedInTheRootEventTable` fails too. |

## Surprises

- **An imported configuration file overrides the importing file** (see 4). The importing file's own values must go in a later document.
- **A slice cannot apply the Boot plugin by id alone**; it needs a convention plugin (`shop.slice-boot`), which is one more Kotlin build file. The plain `runAlone` task needs neither the plugin nor `bootJar` settings, so it keeps the Boot plugin in `shop.app` only.
- **`shared-schema`'s container class is a plain `@Configuration`, not a `@TestConfiguration`**, so its test fixtures need no Spring Boot test library. It sits outside `example.shop`, so component scanning never finds it.
- **`app`'s tests cannot see a missing `shared-schema` dependency** (see 3); a test checks the packaged jar instead.
- **The configuration cache is not reused on the second `check` after a clean build**, because `bootJar` and its main-class lookup are now part of `check` and look at the class folders while the entry is stored. The third run reuses it. CI is not affected, since each run starts clean (**manual try**, 2026-12-07; CI never runs a second build).
- **Only checkout has `@ConfigurationProperties`.** One slice is enough to show a slice prefix with defaults in code; payment has none.
- **A slice's history starts with a baseline row once `__root` exists** (see 7). S7's slice histories had none, because each slice met an empty schema.
- **In a data test the schema switch does nothing** (see 7): the registry is not imported at all, so `event_publication` must come from `__root`.
