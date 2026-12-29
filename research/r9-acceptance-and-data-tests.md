# R9: Cucumber acceptance tests and @DataJdbcTest repository tests (Boot 4.2, Modulith 2.2)

**Question.** How do Cucumber acceptance tests and per-slice `@DataJdbcTest` repository tests fit the stack, used the way their makers intend, without repeating what Spring Boot, Spring Modulith and the chosen test kinds already do?

Research note. No code, no spikes run. All pages read on 2026-12-05.

"Confirmed" means: read on that date at the listed source. "Not confirmed" means: inference or not found in an official source.

Some facts come from reading the published jars on Maven Central (bytecode and `META-INF` files). Those are marked "confirmed (jar)".

## Answer (short)

- Both test kinds have stable releases that work with JUnit 6.1.3, and Boot 4.2.0 manages the `@DataJdbcTest` side. (Confirmed, see Versions table.) Cucumber on Spring Framework 7.1 and Java 25 is not confirmed: cucumber-spring is built against Spring 7.0.10. Spike S6.
- Cucumber: use `cucumber-bom` 8.1.0. Run it through `cucumber-junit-platform-engine` and wire Spring with `cucumber-spring`. Boot does not manage Cucumber versions. (Confirmed.)
- `@DataJdbcTest` now lives in the `spring-boot-data-jdbc-test` module. Its imports include Flyway when Boot's Flyway module is on the test classpath (confirmed (jar); runtime: spike S7). It does **not** replace a `@ServiceConnection` PostgreSQL data source, so `@AutoConfigureTestDatabase(replace = NONE)` is not needed. (Confirmed.)
- Modulith's per-module Flyway strategy is also imported into the `@DataJdbcTest` slice. With `@ModuleSlicing` it should run only the root migrations plus those of the modules in the test run. (Wiring confirmed (jar); runtime not confirmed. Spike S7.)
- **Slice tests live in the slice.** Every test that checks only one slice's logic lives inside the slice's own codebase: unit, database, module tests with Modulith's `Scenario`, sample-event tests and per-slice Cucumber features. A slice must be movable into another application with the same architecture and take its tests along (as a mental model: it is not actually moved). Only cross-slice tests live in `app`: journeys, `verify()`, the full start and the browser test. This supersedes R3, consequence 1, and the test locations used in spikes S1 and S2 (pull requests [1](https://github.com/fencedslices/spikes-java/pull/1) and [2](https://github.com/fencedslices/spikes-java/pull/2) in fencedslices/spikes-java). Modulith's test support looks for an application class, and the real one is in `app`, so each slice needs a small test-only application class of its own. Whether that works is spike S7's main question.
- Modulith's `Scenario` only works inside JUnit Jupiter. Cucumber runs on its own engine, so Cucumber steps cannot get Modulith's `Scenario` and use Awaitility directly. (Confirmed (jar) and docs; the consequence is an inference.)
- **Known from spike S2** ([pull request 2](https://github.com/fencedslices/spikes-java/pull/2) in fencedslices/spikes-java): in Modulith 2.2.0 the event registry's own schema script runs unless `spring.modulith.events.jdbc.schema-initialization.enabled=false` is set, although the configuration metadata says the default is `false`. Every spike that loads the JDBC event registry sets it to `false` (S8, S6), as the blueprint will.
- Run two spikes here, S7 and S6, with R10's S8 between them: S7, then S8, then S6. S6's per-slice features need a slice started alone, which is S8's question.

## Options compared

| Need | Option | Status | Notes |
|---|---|---|---|
| Run .feature files | `cucumber-junit-platform-engine` 8.1.0 on JUnit Platform 6 | Recommended | Gradle discovers resource-based tests. Confirmed (engine README). |
| Run .feature files | `cucumber-junit` (JUnit 4) or `cucumber-testng` | Rejected | Deprecated in 8.0.0. Confirmed (CHANGELOG). |
| Spring context for Cucumber | `cucumber-spring` + one `@CucumberContextConfiguration` class with `@SpringBootTest` | Recommended | Confirmed (cucumber-spring README). |
| Spring context for Cucumber | Home-made glue (static context holder, own `TestContextManager`) | Not recommended (home-made). | It reimplements cucumber-spring. |
| Async waiting in Cucumber steps | Awaitility | Recommended | Modulith's `Scenario` is not reachable from Cucumber. Inference from jar. |
| Async waiting in `@ApplicationModuleTest` | Modulith `Scenario` | Recommended | Modulith's `Scenario` already wraps Awaitility. Confirmed (Modulith testing docs). |
| Event checks in Cucumber | Spring `@RecordApplicationEvents` / `ApplicationEvents` on the Cucumber config class | Not confirmed. Spike S6. | cucumber-spring runs test execution listeners. Whether this listener works per scenario is unknown. |
| Event checks in Cucumber | Home-made `@ScenarioScope` event recorder bean | Home-made | Fallback if the above fails. |
| DB for tests | `@ServiceConnection` on a PostgreSQL Testcontainers container | Recommended | Confirmed (Boot Testcontainers docs). |
| DB for tests | `@DynamicPropertySource` with `spring.datasource.*` | Allowed, more verbose | Confirmed (Boot docs). |
| DB for tests | Hand-written `spring.datasource.*` in test properties | Not recommended (home-made). | Duplicates `@ServiceConnection`. |
| Container lifecycle | `@Bean` container in `@TestConfiguration`, or `@ImportTestcontainers` | Recommended | Boot docs prefer these with cached contexts. Confirmed. |
| Container lifecycle | `@Testcontainers` + static `@Container` field | Avoid for Spring tests | Boot docs warn about cached contexts. Confirmed. It is also a Jupiter extension, so under Cucumber it does not run. The second point is not confirmed. |
| Container reuse across JVMs | Testcontainers reuse flag | Not used | Home-made config per developer machine. Not researched. |
| Where slice tests find a Spring Boot application | A test-only `@SpringBootApplication` in the slice's test sources, in the shared base package (for example `example.shop`), so the slice's test classpath holds the slice plus the API modules it depends on (see S7 question 1) | Recommended. Spike S7. | Keeps the slice movable. Not confirmed that Modulith detects the slice as one module there, or that `@ApplicationModuleTest` and `@ModuleSlicing` work with it. |
| Where slice tests find a Spring Boot application | Slice tests in `app/src/test/java/<base>/<slice>/`, using the real application | Rejected | Works (S1), but ties the slice's tests to one application. |
| Acceptance steps drive the app | HTTP via Boot 4.2's `RestTestClient` (`@AutoConfigureRestTestClient`) | Recommended | The blueprint's spec defines acceptance as "HTTP plus rows". `TestRestTemplate` is deprecated in 4.2. Confirmed (4.2 Release Notes). |
| Acceptance steps drive the app | The slice's Java API directly | Not recommended | Skips the HTTP contract that acceptance is meant to cover. |
| Repository test slice | `@ApplicationModuleTest` for repository tests | Not recommended | It loads the whole module. That is slower and overlaps the module tests. |
| Awaitility version | Boot-managed 4.3.0 | Recommended | Boot 4.2.0 and the Modulith 2.2.0 starter both pin 4.3.0. Confirmed. |
| Awaitility version | Override to 4.4.0 | Not chosen | New features (see below). Not needed. |

## Versions table

All dates are first publication on Maven Central (the `Last-Modified` of the POM) or the GitHub release date. All read 2026-12-05.

| Artifact | Latest stable | Release date | Boot 4.2 / Spring 7 / JUnit 6 | Source |
|---|---|---|---|---|
| `io.cucumber:cucumber-bom` | 8.1.0 | 2026-11-15 | Yes / Yes (built against Spring 7.0.10, `provided`) / Yes (JUnit 6.1.3). Spring 7.1 itself: not confirmed. | https://repo1.maven.org/maven2/io/cucumber/cucumber-bom/maven-metadata.xml ; https://github.com/cucumber/cucumber-jvm/blob/main/CHANGELOG.md |
| `io.cucumber:cucumber-java` | 8.1.0 | 2026-11-15 | Java 17 baseline (8.0.0). Fine on Java 25: not confirmed. | as above |
| `io.cucumber:cucumber-junit-platform-engine` | 8.1.0 | 2026-11-15 | JUnit Platform 6 (POM uses `junit-jupiter.version` 6.1.3). Confirmed. | https://repo1.maven.org/maven2/io/cucumber/cucumber-junit-platform-engine/8.1.0/cucumber-junit-platform-engine-8.1.0.pom |
| `io.cucumber:cucumber-spring` | 8.1.0 | 2026-11-15 | spring-context / spring-test 7.0.10 `provided`. Confirmed. | https://repo1.maven.org/maven2/io/cucumber/cucumber-spring/8.1.0/cucumber-spring-8.1.0.pom |
| `org.springframework.boot:spring-boot` | 4.2.0 | 2026-11-19 | Spring Framework 7.1.0, JUnit Jupiter 6.1.3. Confirmed. | https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.0/spring-boot-dependencies-4.2.0.pom |
| `org.springframework.boot:spring-boot-data-jdbc-test` (holds `@DataJdbcTest`) | 4.2.0 | 2026-11-19 | n/a | https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html |
| `org.springframework.boot:spring-boot-starter-data-jdbc-test` | 4.2.0 | 2026-11-19 | n/a | https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide |
| `org.springframework.boot:spring-boot-testcontainers` | 4.2.0 | 2026-11-19 | n/a | https://docs.spring.io/spring-boot/reference/testing/testcontainers.html |
| `org.springframework:spring-test` (via spring-core) | 7.1.0 | 2026-11-19 | n/a | https://repo1.maven.org/maven2/org/springframework/spring-core/maven-metadata.xml |
| `org.springframework.modulith:spring-modulith-starter-test` | 2.2.0 | 2026-11-19 (GitHub release 2.2 GA) | Depends on `spring-boot-starter-test` 4.2.0 and `awaitility` 4.3.0. Confirmed. | https://repo1.maven.org/maven2/org/springframework/modulith/spring-modulith-starter-test/2.2.0/spring-modulith-starter-test-2.2.0.pom ; https://github.com/spring-projects/spring-modulith/releases/tag/2.2.0 |
| `org.testcontainers:testcontainers` / `testcontainers-postgresql` / `testcontainers-junit-jupiter` | 2.0.5 | 2026-04-20 | Boot 4.2.0 manages 2.0.5. No direct JUnit dependency. Maintainer says it "works well with JUnit 6.x". Confirmed. | https://github.com/testcontainers/testcontainers-java/releases/tag/2.0.5 ; https://github.com/testcontainers/testcontainers-java/issues/11248 |
| `org.awaitility:awaitility` | 4.4.0 | 2026-11-27 | Boot 4.2.0 manages 4.3.0 (2025-02-21). It has no Spring or JUnit dependency. | https://raw.githubusercontent.com/awaitility/awaitility/master/changelog.txt |
| `org.junit.jupiter:junit-jupiter` | 6.1.3 (6.2.0-M1 is a milestone) | 2026-08-07 | Boot 4.2.0 manages 6.1.3. Confirmed. | https://repo1.maven.org/maven2/org/junit/jupiter/junit-jupiter-api/maven-metadata.xml |

Newest relevant features:

- **Cucumber 8.0.0 (2026-09-24).** JUnit 6 engine. Java 17 baseline. Glue registration and class-name filters via properties. Named hooks. Step definitions "with minimal ceremony" (cucumber/cucumber-jvm#3200). Jackson is now opt-in (cucumber/cucumber-jvm#3206), so DataTable mapping to objects needs it added. `cucumber-junit` and `cucumber-testng` are deprecated. Confirmed (CHANGELOG).
- **Cucumber 8.1.0 (2026-11-15).** `--fail-if-no-tests`. "Spring now requires fewer dependencies". Anonymous classes are no longer loaded as glue. Confirmed (CHANGELOG).
- **Cucumber and JUnit 6.** The maintainer says to align with both `cucumber-bom` and `junit-bom`. One user's Spring Boot 4 problem went away after doing that. Confirmed (cucumber/cucumber-jvm#3119).
- **Boot 4.0.** Test modules are named `spring-boot-<technology>-test`. Test starters bring `spring-boot-starter-test` with them. Flyway needs `spring-boot-starter-flyway`. `@MockBean` and `@SpyBean` are removed in favour of Spring's `@MockitoBean` and `@MockitoSpyBean`. Confirmed (4.0 Migration Guide).
- **Boot 4.x packages.** `@DataJdbcTest` is `org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest`. `@AutoConfigureTestDatabase` is `org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase` in `spring-boot-jdbc-test`. Confirmed (jar).
- **Boot 4.2.** "All `@TypeExcludeFilters` annotations on a test class are now picked up, not only the first one." Confirmed (4.2 Release Notes). That this is what lets `@ModuleSlicing` and `@DataJdbcTest` filters combine is my inference. Not confirmed.
- **Boot 4.2.** `TestRestTemplate` is deprecated; `RestTestClient` with `@AutoConfigureRestTestClient` replaces it. Tests no longer add their `MeterRegistry` beans to Micrometer's global registry, "preventing meter registries from pinning cached application contexts between tests". Confirmed (4.2 Release Notes).
- **`AutoConfigureTestDatabase.Replace.NON_TEST`** (the default since Boot 3.4: present in the 3.4.0 jar, absent in 3.3.0; the class moved to `spring-boot-jdbc-test` in 4.0). It keeps `@ServiceConnection`, `@DynamicPropertySource` and Testcontainers JDBC-URL data sources. Confirmed (Javadoc and jar).
- **Spring Framework 7.0.** Context pausing: cached contexts that are not in use are paused (default `ON_CONTEXT_SWITCH`) and restarted on next use. Confirmed (Spring Framework docs).
- **Modulith 2.0.** Module-specific Flyway migrations. Confirmed (runtime docs).
- **Modulith 2.2.0.** `Scenario` can check that an event does **not** arrive (`notToArrive()`, spring-projects/spring-modulith#1357). Scheduling is disabled automatically in tests (spring-projects/spring-modulith#1995). Confirmed (release notes, testing docs).
- **Awaitility 4.4.0.** `untilThrown(..)`, `untilOrTimeout(..)` returning `AwaitResult`, exponential poll interval, `onTimeout` callback, `failFastWithReason`, getters for defaults. Confirmed (changelog).
- **Testcontainers 2.0.0 (2025-10-14).** JUnit 4 support removed. Modules are prefixed `testcontainers-`, for example `testcontainers-postgresql`. Container classes moved to `org.testcontainers.<module>`. Confirmed (release notes). The 2.0.x patch releases since then add nothing relevant here.
- **PostgreSQL 18 image tag.** `postgres:18-alpine` exists and ran in spike S2.

## Intended use and anti-patterns

### Cucumber-JVM (engine + cucumber-spring)

Intended use:
- Run scenarios on the JUnit Platform with `cucumber-junit-platform-engine`. Gradle supports resource-based discovery. Use `useJUnitPlatform()` and `testDefinitionDirs.from(...)`. Use `includeEngines("cucumber")` to run a single feature. Confirmed (engine README). Checked only in the Cucumber README, not in the Gradle 9.9.3 docs: not confirmed for 9.9.3. Spike S6.
- A `@Suite` + `@IncludeEngines("cucumber")` class is the documented workaround for tools that cannot discover resource-based tests. Confirmed (engine README).
- Exactly one Spring test context per Cucumber run. Put it on one class with `@CucumberContextConfiguration` plus `@SpringBootTest` (or `@ContextConfiguration`, `@ContextHierarchy`, `@BootstrapWith`). "Per execution Cucumber can only launch a single Test Application Contexts." Confirmed (cucumber-spring README). **Consequence:** per-slice features (one slice's context) and the journeys (the whole app) need separate Cucumber runs, each with its own glue package and its own JUnit Platform `@Suite` class or Gradle test task. Inference; S6 tries it.
- Cucumber uses Spring's `TestContextManager`, so "a single Cucumber scenario will mostly behave like a JUnit test". Contexts are cached and shared with other tests that use the same configuration. Confirmed (cucumber-spring README).
- Step definition classes are Spring beans in the `cucumber-glue` scope. They are created before each scenario and dropped after it. Use `@ScenarioScope` for shared per-scenario state. Confirmed (cucumber-spring README).
- Declare mock beans on the context configuration class. Test execution listeners run there, not on ordinary step classes. Confirmed (README). The README still shows `@MockBean`, which Boot 4 removed. Whether `@MockitoBean` on that class works the same way is not confirmed.

Anti-patterns and warnings:
- A second `@CucumberContextConfiguration` class in one run. Not allowed. Confirmed (single-context rule).
- Expecting listener features (mock beans, recorded events) on a plain step class. Confirmed.
- Reading a default `@ScenarioScope` bean from another thread, for example inside an Awaitility poll. It fails unless `proxyMode = ScopedProxyMode.NO`. Confirmed (README; its own example uses Awaitility).
- `@DirtiesContext` together with parallel execution: "will lead to undefined behaviour". Confirmed (README).
- `@DirtiesContext` in general rebuilds the context after each scenario, which is slow. The README offers it only for tests that change the context. Confirmed.
- Not aligning `cucumber-bom` and `junit-bom`. Confirmed (cucumber/cucumber-jvm#3119).
- `cucumber.features` makes other selectors ignored and "may lead to multiple executions of Cucumber". Confirmed (engine README).
- Parallel execution is off by default and opt-in. Confirmed (engine README).

### Spring Boot test slices, @ServiceConnection, Testcontainers, context caching

Intended use:
- `@DataJdbcTest` from `spring-boot-data-jdbc-test`. It configures a `JdbcTemplate` and Spring Data JDBC repositories. Only `AbstractJdbcConfiguration` subclasses are scanned. Plain `@Component` and `@ConfigurationProperties` beans are not. Tests are transactional and roll back by default. Confirmed (Boot reference).
- Chain of slice imports (Boot 4.2.0). Confirmed (jar):
  - `@DataJdbcTest` → `@AutoConfigureDataJdbc` (imports `DataJdbcRepositoriesAutoConfiguration`)
  - → `@AutoConfigureJdbc` (data source, transactions, `JdbcClient`, `JdbcTemplate`, optional `ServiceConnectionAutoConfiguration`)
  - → `@AutoConfigureDataSourceInitialization` → `spring-boot-flyway` adds `FlywayAutoConfiguration` to that import list.
  - So **Flyway is imported into `@DataJdbcTest`** when `spring-boot-flyway` (via `spring-boot-starter-flyway`) is on the test classpath. Confirmed (jar). Behaviour at runtime: spike S7.
  - The appendix table on docs.spring.io does not list Flyway for `@DataJdbcTest`. Confirmed (appendix). That it lists only the test modules' own imports is an inference. Not confirmed.
- `@ServiceConnection` on a container makes a `ConnectionDetails` bean. It "take[s] precedence over any connection-related configuration properties". Confirmed (Boot Testcontainers docs).
- `@AutoConfigureTestDatabase` default is `Replace.NON_TEST`. It does not replace a data source that "includes `ContainerImageMetadata` (including `@ServiceConnection` annotated Testcontainers databases…)". Confirmed (Javadoc 4.2.0).
- Prefer containers as `@Bean`s in a `@TestConfiguration`, or `@ImportTestcontainers`. Container beans start before all other beans. They stop after them. They live as long as the cached context, and "a single test container instance can, and often is, retained across execution of tests from multiple test classes". Confirmed (Boot Testcontainers docs).
- The cache key includes `@DynamicPropertySource`, bean overrides such as `@MockitoBean`, profiles, `@TestPropertySource`, and Boot's context customizers. The cache holds at most 32 contexts (LRU; `spring.test.context.cache.maxSize`). Set `org.springframework.test.context.cache` to DEBUG to see stats. Confirmed (Spring Framework docs).

Anti-patterns and warnings:
- Adding `@AutoConfigureTestDatabase(replace = NONE)` "to be safe". It is redundant with `@ServiceConnection` since Boot 3.4. Confirmed (Javadoc and the 3.3.0 and 3.4.0 jars). Harmless, but it is noise.
- Static `@Container` with `@Testcontainers` in Spring tests. The JUnit extension stops the container after the class. A cached context can outlive it: "later tests or bean destruction callbacks may fail". Confirmed (Boot docs).
- `@MockitoBean` with different field names, or different mocks per class. Each set makes a new context. "make sure to name the fields consistently to avoid creating unnecessary contexts." Confirmed (Spring Framework docs).
- `@DirtiesContext` removes the context from the cache and rebuilds it. Confirmed.
- Forking a JVM per test class kills caching. Confirmed (Spring Framework docs). Gradle's `forkEvery` has the same effect. Not confirmed (Gradle not read).
- Several `@…Test` slice annotations on one class "is not supported". Confirmed (Boot reference).
- Slice-specific config (`@EnableXxx`) on the main `@SpringBootApplication` class leaks into every slice. Confirmed (Boot reference).
- Context pausing can slow suites. `spring.test.context.cache.pause=never` turns it off. Confirmed (Spring Framework docs).
- Testcontainers JUnit extension: "Using it with parallel test execution is unsupported". Confirmed (Testcontainers JUnit 5 docs).

### Spring Modulith testing and per-module Flyway

Intended use:
- `@ApplicationModuleTest` runs one module. Modes are `STANDALONE` (default), `DIRECT_DEPENDENCIES` and `ALL_DEPENDENCIES`. It limits auto-configuration, component scanning and entity scanning to the module's packages. Mock beans from other modules with `@MockitoBean`. Confirmed (testing docs).
- `@ModuleSlicing` is "the foundation of `@ApplicationModuleTest`". Combine it with a Boot slice to get vertical plus horizontal slicing. The docs example uses `@DataJpaTest`. Confirmed (testing docs). Use with `@DataJdbcTest`: not shown in the docs. Not confirmed. Spike S7.
- `@ModuleSlicing` also sets `@TestInstance(PER_CLASS)` and `@TestConstructor(autowireMode = ALL)`. It registers the `Scenario` and `PublishedEvents` resolvers. Confirmed (jar).
- `Scenario`: stimulate or publish, then `andWaitForEventOfType(..)` / `andWaitForStateChange(..)`. `customize(..)` takes an Awaitility `ConditionFactory`. `ScenarioCustomizer` sets defaults globally. `notToArrive()` waits the full timeout. Confirmed (testing docs).
- Per-module Flyway. Turn it on with `spring.modulith.runtime.flyway-enabled=true`. Root migrations move to `db/migration/__root` and use the default history table. Each module uses `db/migration/<module>` and `flyway_schema_history_<module>`, with baseline 0 and baseline-on-migrate. Version numbers are per module. Migrations run in module-dependency order. Locations ending in a wildcard are not changed. Confirmed (runtime docs).
- "The application module test integration will only execute the default migration and the ones for modules included in the test run." Confirmed (runtime docs).
- How this is wired. Confirmed (jar):
  - `spring-modulith-runtime` registers a `FlywayMigrationStrategy` bean. It is conditional on `spring.modulith.runtime.flyway-enabled=true`.
  - Its `ActiveModules` filter checks for a `ModuleTestExecution` bean, which `@ModuleSlicing` / `@ApplicationModuleTest` create.
  - `spring-modulith-runtime` adds its auto-config to the `@DataJdbcTest`, `@JdbcTest`, `@DataJpaTest`, `@DataR2dbcTest` and `@JooqTest` slice import lists.
  - So the Modulith Flyway strategy **is** present in a `@DataJdbcTest` slice when `spring-modulith-runtime` is on the test classpath and the property is set. Runtime result: spike S7.
- A custom `MigrationFilter` bean can narrow migrations further. Confirmed (runtime docs).

Anti-patterns and warnings:
- `Scenario` runs the stimulus in a **new** transaction. "state changes of the database triggered by the stimulus will **never** be rolled back and have to be cleaned up manually." Use `andCleanup(..)`. Confirmed (testing docs).
- Many cross-module bean references in a module test "is usually a sign of high coupling". Prefer events. Confirmed (testing docs).
- Global version numbering across modules is wrong under per-module Flyway. Versions are per module. Confirmed (runtime docs).
- Each different `@ApplicationModuleTest` mode or set of `@MockitoBean`s is a different cache key, so one more context. That follows from Spring's cache rules. Not confirmed for Modulith specifically.

### Testcontainers

Intended use: static `@Container` fields are shared by the methods of one class. Instance fields start per method. The singleton pattern is an option. Confirmed (Testcontainers JUnit 5 docs). With Spring Boot, prefer Spring-managed containers (see above). Confirmed (Boot docs).
Warnings: the JUnit extension is "only been tested with sequential test execution". Shared containers cannot be declared in nested classes. Confirmed.

### Awaitility

Intended use: poll a condition until it holds. Default timeout is 10 s. Default poll interval and delay are 100 ms. `untilAsserted` works with AssertJ. Defaults can be set globally and reset. Confirmed (wiki).
Warnings:
- "Awaitility does nothing to ensure thread safety or thread synchronization!" Confirmed (wiki).
- Conditions run on another thread, so `ThreadLocal`s and transactions bound to the test thread are not visible there. Use `pollInSameThread()` with care. Confirmed (wiki).
- Under parallel runs, the global uncaught-exception handler is shared. Confirmed (wiki).
- This matters for Cucumber. It clashes with default `@ScenarioScope` proxies (see above). Confirmed (cucumber-spring README).

## Overlaps

1. **Modulith's `Scenario` vs Awaitility.** Modulith's `Scenario` already wraps Awaitility, transactions and event capture. Confirmed (testing docs). In `@ApplicationModuleTest`, use it and `customize(..)`, not Awaitility directly. Cucumber steps cannot reach it (see Answer), so they use Awaitility, with one default set once in the Cucumber setup.
2. **@ServiceConnection vs hand-wired datasource properties.** `@ServiceConnection` wins over `spring.datasource.*` and keeps `@AutoConfigureTestDatabase` from replacing the data source. Confirmed. Hand-wired URL, user and password in test YAML duplicate it. `@DynamicPropertySource` is the documented fallback, not a parallel path. Confirmed.
3. **cucumber-spring vs home-made glue.** cucumber-spring already does context caching (through `TestContextManager`), per-scenario glue scope, `@ScenarioScope`, and listener-based features. Confirmed. Do not build a static context holder or own hooks to start Spring.
4. **Migrations in `@DataJdbcTest`.** Boot and Modulith already wire Flyway and the per-module strategy into the slice (see "How this is wired"). Do not write a home-made "run my slice's migrations" helper.
5. **Event capture.** Modulith's `Scenario` / `PublishedEvents` in module tests. In Cucumber, Spring's `@RecordApplicationEvents` may work because cucumber-spring runs test execution listeners. Not confirmed. Spike S6. A home-made recorder is only a fallback.
6. **Container lifecycle.** Boot-managed container beans or `@ImportTestcontainers` replace `@Testcontainers` + `@Container` in every Spring test kind. Confirmed (Boot docs). One shared container configuration class per Gradle module avoids one container per test class. That relies on the context cache; the exact behaviour is a spike item.
7. **The event schema script.** Flyway owns `event_publication`. The registry's own script must be switched off with `spring.modulith.events.jdbc.schema-initialization.enabled=false` (spike S2), in every test kind that loads the JDBC event registry.
8. **Division of work, so nothing is tested twice.** See Choices, item 2. It maps onto the test kinds of the blueprint's spec (unit, database, slice, structure, acceptance) and the kinds covered in R5 and R6.

| Test kind | Spec kind | Lives in | Owns | Does not test |
|---|---|---|---|---|
| Unit | unit | slice | Domain rules, value objects, pure logic | Spring, DB, events |
| `ApplicationModules.verify()` | structure | `app` | Module structure and allowed dependencies | Behaviour |
| `@DataJdbcTest` | database | slice | Aggregate save/load mapping. The slice's own migrations apply. The slice's tables only. Custom queries. | Services, events, other slices |
| `@ApplicationModuleTest` + Modulith's `Scenario` | slice | slice | The slice's event contract (in and out), wiring inside the slice, transaction boundaries. Also the stand-in for absent slices (R6b: `Scenario.publish`). | Mapping details (database test), business wording (Cucumber) |
| Sample-event JUnit test (R5), producer side | slice | the producing slice, against its API module's committed samples | That old event JSON still reads into the current event class | Behaviour |
| Sample-event check (R6b), consumer side | slice | each consuming slice | That the producer's committed samples deserialize into the class the consumer uses (needed because the publication registry serializes events) | Behaviour |
| Catalogue test (spike S2) | structure | `app` | Table names by slice and no foreign key across slices, over all slices' migrations | Behaviour |
| Cucumber per slice | acceptance | slice | Business examples in domain language, over HTTP (`RestTestClient`) against the slice started alone, with a few row checks | Every edge case (unit), event fields (slice, R5) |
| Cucumber journeys | acceptance | `app` | Checkout → payment over HTTP, all modules, real DB (iteration 2 on) | Single-slice rules; the UI |
| Browser test (R6a) | acceptance, UI | `app` | Order to shipment through the pages (iteration 3) | Business rules the Cucumber journey already checks; it checks that the pages are wired |

The main overlap risks:
- Per-slice Cucumber features and `@ApplicationModuleTest` + Modulith's `Scenario`. Both drive one slice through Spring. Rule proposed: Cucumber checks what a business reader cares about (status, totals, rows); the slice test owns events.
- The Cucumber journey and the browser test. Both cover order to shipment. Rule proposed: the journey owns the business outcome; the browser test only checks that the pages reach it, with one happy path.

## Open: only a try can tell

### S7: slice tests inside the slice, with `@DataJdbcTest` under Modulith per-module Flyway

Tried in [`s7-slice-tests`](../s7-slice-tests/).

1. A test-only `@SpringBootApplication` in the slice's test sources, in the shared base package. Which modules does Modulith detect? Expected: for checkout, one module `checkout`. For payment, `payment` plus a `checkout` module made of `checkout-api`'s types, since one module may span two jars (spike S4). Does `@ApplicationModuleTest` in STANDALONE mode still start only payment's beans, and does Modulith's `Scenario` run?
2. Does `@DataJdbcTest` start there? (a) Does Flyway run only `db/migration/<slice>` into `flyway_schema_history_<slice>`? (b) Is `@ModuleSlicing` needed, or is a plain `@DataJdbcTest` enough because only the slice's migrations are on its classpath? (c) If Modulith's strategy cannot run, which Boot-only Flyway settings give the same folder and history table?
3. Does the slice's test build depend only on its own module and on other slices' API modules, never on `app` or another slice's implementation? (The portability rule; starting a slice alone with its own configuration is R10's spike S8.)
4. Does `@ModuleSlicing`'s type filter combine with `DataJdbcTypeExcludeFilter` on Boot 4.2? The 4.2 change that picks up all filters suggests yes.
5. "Each slice sees only its own tables". Can the test show that another slice's table is missing? This depends on a fresh container per JVM, and on Testcontainers reuse being off.
6. Does `@ServiceConnection` on a `@Bean` PostgreSQL container keep the data source with the default `NON_TEST` replace? Does Flyway run against it before the repositories are used? Do test rows roll back?
7. Does the test application class stay out of the slice's jar and out of `app`'s `verify()`? How many contexts per slice, and how long do they take?

Already answered by S2, not asked again: the per-slice history table names and baseline 0, and Flyway 12.11 with `flyway-database-postgresql` on PostgreSQL 18.

### S6: Cucumber, one journey across two slices with Testcontainers

Tried in [`s6-cucumber-journey`](../s6-cucumber-journey/).

1. Do `cucumber-bom` 8.1.0 + `junit-bom` 6.1.3 + Boot 4.2.0 run under Gradle 9.9.3 with resource discovery?
2. Two Cucumber runs, one per context: the journey in `app` (whole application) and one slice's features in the slice's module (the slice started alone as in S8). Does each run, with its own `@Suite` class and glue package, work, and does Gradle run both?
3. Can the `@CucumberContextConfiguration` class carry `@SpringBootTest` + `@Import` of a container configuration with `@ServiceConnection`, and get the container started? Does `@Testcontainers` (a Jupiter extension) do nothing under the Cucumber engine, as inferred above?
4. Does cucumber-spring 8.1.0, built against Spring 7.0.10, work with Spring 7.1.0? Look for linkage errors and context pausing effects.
5. Do steps drive the app over HTTP with `RestTestClient` on a random port?
6. Does `@MockitoBean` on the Cucumber configuration class work? (The README still shows the removed `@MockBean`.)
7. Can events be checked with Spring's `@RecordApplicationEvents` / `ApplicationEvents` per scenario under cucumber-spring?
8. Can the slice started alone as in S8 (its test application, or `@ApplicationModuleTest` on it) serve as the context for the per-slice features? The Jupiter-only parts (Modulith's `Scenario` resolver, `PER_CLASS`) do not apply to Cucumber.
9. Do async Modulith listeners complete within an Awaitility wait? Does a `@ScenarioScope` bean need `proxyMode = NO` in that poll?
10. Cleanup between scenarios. There is no rollback across async listeners. Which works: truncating the slice's tables, unique ids per scenario, or something else? To be chosen once the options are seen.
11. Is one context shared by all journey scenarios and by `app`'s JUnit tests with the same configuration? Check the cache DEBUG log.

Parallel scenarios are not tried; they stay off (`@DirtiesContext` + parallel is undefined).

### Why separate spikes

- They answer different questions. S7 covers how a slice tests itself alone: its test application, migrations and table isolation. S6 covers the Cucumber engine, contexts and async behaviour.
- They fail in different places. A merged spike would hide which layer broke.
- S7 is small and fast. Its test application and container setup are copied into S8 and S6, since each spike has its own build.

## Choices

1. **Gherkin `.feature` files and Cucumber.** Used, although it is a non-Java artifact.
2. **Division of work.** As in the table under Overlaps, with one test kind per assertion.
3. **Event checks in Cucumber.** Spring's `ApplicationEvents` sees only events published on the test's own thread, so the journey checks the publication record instead, and there is no home-made recorder ([`s6-cucumber-journey`](../s6-cucumber-journey/)).
4. **Database cleanup in Cucumber.** A hook waits for every event publication, then empties the tables the migrations did not fill ([`s6-cucumber-journey`](../s6-cucumber-journey/)).
5. **Containers.** `@Bean` with `@ServiceConnection` in a `@TestConfiguration`, with no Testcontainers reuse on developer machines, because reuse is home-made configuration.
6. **Awaitility.** The Boot-managed 4.3.0, because the newer features are not needed.
7. **Parallel Cucumber.** Off.
8. **PostgreSQL image.** `postgres:18-alpine`, with no digest pin in spikes.
9. **Spikes.** S7, then S8 (R10), then S6, because each builds on the one before.

Where tests live: every test of one slice's logic lives inside the slice's own code, and only cross-slice tests live in `app`, so a slice can move to another application. See the Answer.

## Trials

- S7, slice tests inside the slice: [`s7-slice-tests`](../s7-slice-tests/).
- S6, a Cucumber journey across two slices: [`s6-cucumber-journey`](../s6-cucumber-journey/).

## A slice that uses another slice's tables (tried 2026-12-26 to 2026-12-29)

A data test needs no extra tool for this. Its database holds only the shared event table and the slice's own tables, so a query, mapped class, join, write or `JdbcTemplate` call on another slice's table fails with `relation "…" does not exist` when the test runs it. This holds only while the test database is built from the slice's own migrations and the shared event table; in the trial each slice was its own Gradle module. Reads of the shared event table are not caught.

Tried and dropped: a test helper that recorded the SQL of every repository method without running it and had PostgreSQL prepare each statement, so that methods no test calls were checked too. It worked, but cost about 230 lines of its own code, needed a test value for each parameter type and a `CAST` where PostgreSQL cannot infer a type, and still missed branches no test runs and child tables that only a read reaches. The plain data test covers what runs; the rest is left to reading the code.

## A slice that calls its own application over HTTP (tried 2026-12-26 to 2026-12-29)

No technical block is used. `@ApplicationModuleTest` starts no web server by default, so in such a test a call to the application's own address may find no server (not tried against a self-call).

Tried and dropped: a test-only filter on Spring Boot's HTTP clients that refused calls to loopback addresses, and a structure test that made clients come from Spring Boot's builders. Together they caught only a whole-application test pointed at its own port, had several ways around it (the machine's own address, a client's own connection factory, test classes that switch the filter off), and missed the real risk: a client pointed at the application's public name. Reading the code of the slice's interface for outside systems covers that.

## Sources (URL + date read)

All read on 2026-12-05.

- https://github.com/cucumber/cucumber-jvm/blob/main/CHANGELOG.md
- https://github.com/cucumber/cucumber-jvm/blob/main/cucumber-spring/README.md
- https://github.com/cucumber/cucumber-jvm/blob/main/cucumber-junit-platform-engine/README.md
- https://github.com/cucumber/cucumber-jvm/issues/3119
- https://repo1.maven.org/maven2/io/cucumber/cucumber-bom/maven-metadata.xml (and the cucumber-java, cucumber-spring, cucumber-junit-platform-engine metadata and 8.1.0 POMs)
- https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html (4.2.0)
- https://docs.spring.io/spring-boot/reference/testing/testcontainers.html (4.2.0)
- https://docs.spring.io/spring-boot/appendix/test-auto-configuration/slices.html (4.2.0)
- https://docs.spring.io/spring-boot/api/java/org/springframework/boot/jdbc/test/autoconfigure/AutoConfigureTestDatabase.Replace.html (4.2.0)
- https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide
- https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.2-Release-Notes
- https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.0/spring-boot-dependencies-4.2.0.pom
- Jars inspected (META-INF imports and bytecode):
  - https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-data-jdbc-test/4.2.0/spring-boot-data-jdbc-test-4.2.0.jar
  - https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-jdbc-test/4.2.0/spring-boot-jdbc-test-4.2.0.jar
  - https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-flyway/4.2.0/spring-boot-flyway-4.2.0.jar
  - https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-test-autoconfigure/4.2.0/spring-boot-test-autoconfigure-4.2.0.jar
  - https://repo1.maven.org/maven2/org/springframework/modulith/spring-modulith-runtime/2.2.0/spring-modulith-runtime-2.2.0.jar
  - https://repo1.maven.org/maven2/org/springframework/modulith/spring-modulith-test/2.2.0/spring-modulith-test-2.2.0.jar
- https://docs.spring.io/spring-framework/reference/testing/testcontext-framework/ctx-management/caching.html (7.1.0)
- https://docs.spring.io/spring-framework/reference/testing/testcontext-framework/ctx-management/context-pausing.html
- https://docs.spring.io/spring-framework/reference/testing/annotations/integration-spring/annotation-mockitobean.html
- https://docs.spring.io/spring-modulith/reference/testing.html (2.2.0)
- https://docs.spring.io/spring-modulith/reference/runtime.html (2.2.0)
- https://github.com/spring-projects/spring-modulith/releases/tag/2.2.0
- https://repo1.maven.org/maven2/org/springframework/modulith/spring-modulith-starter-test/2.2.0/spring-modulith-starter-test-2.2.0.pom
- https://github.com/testcontainers/testcontainers-java/releases/tag/2.0.0
- https://github.com/testcontainers/testcontainers-java/releases/tag/2.0.5
- https://github.com/testcontainers/testcontainers-java/issues/11248
- https://java.testcontainers.org/test_framework_integration/junit_5/
- https://raw.githubusercontent.com/awaitility/awaitility/master/changelog.txt
- https://github.com/awaitility/awaitility/wiki/Usage
- https://repo1.maven.org/maven2/org/junit/jupiter/junit-jupiter-api/maven-metadata.xml
