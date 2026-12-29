# R10: Slices with their own configuration, startable alone

**Question.** Why can't each slice (checkout, payment, shipping) carry its own `application.yml` and be started on its own as an app, and what is the way Spring Boot 4.2, Spring Modulith 2.2 and Gradle 9.9 intend for this?

Markers: **C** = confirmed (source number from the list at the end, all read 2026-12-05). **NC** = not confirmed. **HM** = home-made or non-Java option.

## Answer (short)

- A slice can have its own configuration. It cannot do so with a file called `application.yml` in its jar. Boot loads `application.*` from the classpath root and the first match wins. A second copy in another jar is not read. (C [10], [11])
- Boot's intended ways for a library: configuration keys under its own prefix with defaults in code (`@ConfigurationProperties`), a uniquely named file that the *application* imports with `spring.config.import`, or an `EnvironmentPostProcessor`. (C [1], [2], [8], [10])
- A slice can be started alone. Boot documents the pattern for an application project: a test-only application class in `src/test`, started with `bootTestRun`, with containers from a `@TestConfiguration` with `@ServiceConnection` beans. (C [3], [4]) Using it in a slice, which has no real application class of its own, is an adaptation, not a documented pattern. (NC → S8)
- A real `@SpringBootApplication` in a slice's `src/main` is a trap: Modulith takes the first bean with `@SpringBootApplication` as the root. (C [21]) Do not do it.
- Spring Modulith 2.2 has no module-specific configuration, and no documented support for modules in separate build artifacts. Two community threads report the problem; no maintainer answered. (C [12], [14], [15], [16], [17])
- Whether Modulith sees exactly one module when a test application class sits in the shared base package inside one slice's tests is plausible from the code but must be tried. That is spike S7 (research R9); S8 builds on it.

## Options compared

| Need | Option | Fits Boot intent | Notes |
|---|---|---|---|
| Slice config | `application.yml` in slice `src/main` | No | First match wins; others ignored (C [10], [11]) |
| Slice config | `@ConfigurationProperties("shop.checkout")`, defaults in code | Yes | Maintainer-named default mechanism (C [8], [10]) |
| Slice config | `checkout.yml` in slice + `spring.config.import` in app | Yes | The importer must list it; the slice cannot self-register (C [1]) |
| Slice config | `@PropertySource` | Not recommended | No YAML; added too late for `logging.*`, `spring.main.*` (C [1], [2]) |
| Slice config | `EnvironmentPostProcessor` in slice | Yes, documented | Code you own; registered in `META-INF/spring.factories` (C [2]); HM |
| Slice config | Boot "config contributed by jars" | Not available | spring-projects/spring-boot#24688 open, "pending-design-work" (C [10]) |
| Start alone | Test-only `@SpringBootApplication` in slice `src/test` + `bootTestRun` | Partly | Pattern documented for an application project (C [3], [4]); use in a library slice NC → S8 |
| Start alone | `@SpringBootApplication` in slice `src/main` | No | Two roots on app classpath; Modulith picks first (C [21]) |
| Start alone | Own Gradle `JavaExec` task, no Boot plugin in slice | Not documented | Keeps the planned build layout unchanged; HM |

## Findings

### 1. Slice-owned configuration

- Boot loads `application.properties` and `application.yaml` from the classpath root, then classpath `/config`, then the current directory. Later entries override earlier ones. (C [1])
- Several jars with `application.*`: "the first match wins" (a maintainer in spring-projects/spring-boot#24688, open since 2021-01-07). (C [10]) Maintainers call it "just a classpath ordering problem" and, in 2016, sorted directory listings in unpacked archives so the result is stable. (C [11]) So the others are ignored, not merged. Whether Boot 4.2 warns about it: NC.
- `spring.config.import`: imported documents sit "immediately below the one that declares the import". `optional:` allows a missing file. `classpath:` works. Each import loads once. (C [1]) The app's `application.yml` would list `classpath:checkout.yml` etc. A slice cannot add itself to that list.
- `@PropertySource`: cannot load YAML or multi-document files. Its sources arrive at context refresh, too late for `logging.*` and `spring.main.*`. The how-to says "we do not recommend it" on the main class. (C [1], [2])
- `EnvironmentPostProcessor`: registered as `org.springframework.boot.EnvironmentPostProcessor=...` in `META-INF/spring.factories`. The documented example loads a YAML file and adds it *last*, so normal locations win. (C [2]) It is the documented way for a jar to bring a config file without the app naming it (C [2]); that it is the only way is NC. spring-projects/spring-boot#24688 frames it as the current workaround. (C [10])
- `@ConfigurationProperties`: Boot tells starter authors to use a unique namespace they own, document keys with field Javadoc, and generate metadata. Defaults go in field initialisers or `@DefaultValue`. (C [8], [1]) A maintainer: "We already have support for configuring a property's defaults by initialising the field's value or using `@DefaultValue`." (C [10])
- Config in auto-configuration jars: the auto-configuration page names no way for a jar to ship property defaults or files. (C [8]) The feature request is spring-projects/spring-boot#24688, still open. (C [10])
- Library recommendation: the Boot docs I read have no sentence saying "libraries must not ship `application.properties`". (NC) The guidance is indirect: unique prefix and defaults in code (C [8]), plus first-match-wins (C [10]).
- Spring Modulith 2.2: no module-specific configuration or properties. Its only properties are global (`spring.modulith.*`). (C [12], [14], [15])

### 2. Starting one slice alone

- Boot's pattern: `src/test/java/com/example/TestMyApplication.java` with `SpringApplication.from(MyApplication::main).with(MyContainersConfiguration.class).run(args)`. Containers are `@Bean @ServiceConnection` in a `@TestConfiguration(proxyBeanMethods = false)`. Boot starts and stops them. (C [3])
- Run it with `bootTestRun`. It is a `BootRun` that uses a main class from the test source set's output and the test runtime classpath. All `bootRun` options apply. (C [4]) DevTools needs `testAndDevelopmentOnly` for `bootTestRun` to see changes. (C [3])
- A slice has no `MyApplication::main` to point `from(...)` at. So its test-only class is its own `@SpringBootApplication` with a `main` that calls `SpringApplication.run` and `@Import`s the container configuration. (NC, follows from [3])
- How `bootTestRun` auto-detects the test main class, and whether `springBoot { mainClass }` applies to it, is not documented. Setting `mainClass` on the task should work because all `bootRun` options apply. (NC, follows from [4])
- A `@SpringBootApplication` in slice `src/main`, on `app`'s classpath:
  - Boot recommends one main class in a root package above the others; component scan starts there. (C [9]) Boot says nothing about a second `@SpringBootApplication`. (C [9]) That `app`'s scan would register the slice's class as a configuration and so enable a second scan from the slice package: NC.
  - Boot tests search *up* from the test's package for `@SpringBootApplication` or `@SpringBootConfiguration`. (C [7]) A slice-level class would shadow `app`'s class for tests in that slice package. (NC, follows from [7])
  - Modulith runtime: `SpringBootApplicationRuntime.getMainApplicationClass()` takes the **first** bean definition annotated with `@SpringBootApplication`. (C [21]) With two, the root is whichever comes first. The modules would then be sub-packages of the wrong package. That is the "wrong root" risk.
- No documented guidance on any of this in Boot or Modulith. (NC)

### 3. Spring Modulith with a per-slice application class

- `ApplicationModules.of(Application.class)`: modules are the direct sub-packages of that class's package, unless `spring.modulith.detection-strategy` says otherwise. `@Modulithic` adds `systemName`, `sharedModules`, `additionalPackages`. (C [12])
- `@ApplicationModuleTest` / `@ModuleSlicing` find the root by: classes listed in the annotation, then the test class, then `AnnotatedClassFinder(SpringBootApplication.class)` walking up packages. It needs `@SpringBootApplication`, not just `@SpringBootConfiguration`. (C [20]) What a user sees when none is found is likely Boot's "Unable to find a @SpringBootConfiguration" first, as in [17]. (NC)
- Community reports: with each module in its own build module and the app class elsewhere, `@ApplicationModuleTest` fails ("Unable to find a @SpringBootConfiguration", "Modulith root type must not be null"). (C [16], [17]) No maintainer reply in either thread. (C [16], [17]) spring-projects/spring-modulith#827 notes it works when the `@SpringBootApplication` class is in the same build module. (C [17]) This supports a test-only application class per slice.
- With `example.shop.TestCheckoutApplication` in checkout's `src/test`, Modulith would see as modules the direct sub-packages of `example.shop` *present on the test classpath*. That is `checkout`, plus another slice's API module if checkout depends on one (the main event in the blueprint's spec). There is no shared kernel. NC → S7 (R9).
- Bootstrap modes: `STANDALONE` (default), `DIRECT_DEPENDENCIES`, `ALL_DEPENDENCIES`. Beans that reach another module should be mocked. (C [13]) With only one slice on the classpath, other modes have nothing to add. (NC)
- Per-module Flyway: with `spring-modulith-runtime` and `spring.modulith.runtime.flyway-enabled=true`, root migrations go to `db/migration/__root` (default history table). Each module gets `db/migration/<id>` and `flyway_schema_history_<id>`, baseline 0. Tests run only the migrations of included modules. (C [14], [22]) Folder names must equal module identifiers, and the runtime jar must be present. (maintainer, C [18]) The runtime jar also registers its auto-configuration for `@DataJdbcTest` etc. (C [25]) — NC that per-module Flyway then works under `@DataJdbcTest`.
- Module identifiers come from a precomputed `META-INF/spring-modulith/application-modules.json` if present (written by an AOT processor), otherwise from the runtime. (C [19]) Only relevant if AOT is used. (NC)
- Multi-artifact modules or "running a module alone": no documented support. Extension points are `ApplicationModuleSourceFactory` in `spring.factories` and `spring.modulith.detection-strategy`. (C [12]) No maintainer statement found. (NC)

### 4. Where `event_publication` comes from when a slice starts alone

- The table lives in `app`'s `db/migration/__root`. A slice alone does not have `app` on its classpath. So `__root` is missing. Flyway then runs no root migration (NC: behaviour on a missing location → S8).
- Modulith's own initializer: the auto-configuration is `@ConditionalOnProperty(..."schema-initialization.enabled", havingValue = "true", matchIfMissing = true)` and runs after Flyway. (C [23]) So it is **on** when the property is unset. The 2.2 appendix contradicts itself: its table says default `true`, its schema section says to set it to `true` to get the schema. (C [15]) The jar's `spring-configuration-metadata.json` says `defaultValue: false`. (C [24]) The code decides. This agrees with spike S2 ([29]) and **corrects research R3**, which said the default is `false`; R3 is corrected (2026-12-06).
- The jar ships DDL for PostgreSQL in `schemas/v1` and `schemas/v2`. (C [24]) Modulith 2.2 uses `v2` unless `spring.modulith.events.jdbc.use-legacy-structure=true` (`JdbcConfigurationProperties` and `DatabaseType.getSchemaBase` at tag 2.2.0). (C [23]) So `__root` uses the v2 DDL, as S2 and S4 did.
- Options:
  - a) Copy `__root` into each slice's `src/test/resources`. Simple. Three copies drift. HM.
  - b) One shared fixture in the test fixtures of `shared-schema` (the small shared module described under Choices) holding `db/migration/__root`. One copy for tests; `app` still has its own. HM.
  - c) Move `__root` out of `app` into a small main-code module that `app` and the slices' tests both use. One copy in total. NC that Flyway finds `classpath:db/migration/__root` inside another jar → S8. HM.
  - d) Let Modulith's initializer create the table in slice-alone runs. No file to copy, but two sources of DDL (Flyway in `app`, initializer in the slice), against the blueprint's spec for the build. Not tried. HM.

### 5. Gradle

- Applying the Boot plugin with `java` creates `bootJar`, `bootBuildImage`, `bootRun` and `bootTestRun`, and gives `jar` the `plain` classifier. (C [5]) So `bootTestRun` needs the Boot plugin in the slice. (C [4], [5])
- `bootJar` looks for a main class in the *main* source set. (C [6]) A slice has none. That `bootJar`/`assemble` then fails, and that `tasks.named("bootJar") { enabled = false }` fixes it: NC (the docs only show disabling `jar` [6]) → S8.
- Main-class detection on Java 25: package-private and parameterless `main` support landed in Boot 3.5.7 (spring-projects/spring-boot#47309). A later report says a parameterless `void main()` still failed. (C [28]) Use `public static void main(String[])` in test app classes to stay safe. (NC that it is needed)
- Convention plugins: Gradle presents them (in `buildSrc` or an included build) as the way to share logic, and calls cross-project configuration "improper". (C [27]) A `shop.slice` convention plugin could apply the Boot plugin, turn off `bootJar`/`bootBuildImage`, and set `bootTestRun.mainClass`. NC → S8. **This changes the build layout** (R8: the Boot plugin only in `shop.app`), and leaves `shop.app` nearly empty. The alternative that keeps the layout is a plain `JavaExec` task in `shop.slice` that runs the test application class from the test runtime classpath. Both are tried in S8.
- `java-test-fixtures` creates a `testFixtures` source set. The project's own tests see it automatically. Others use `testImplementation(testFixtures(project(":lib")))`. (C [26]) A shared `@ServiceConnection` PostgreSQL configuration fits there. That `src/testFixtures/resources` (e.g. `__root`) is published too: NC (page does not mention resources).
- Pitfall: if a slice's test application class is put in `testFixtures`, every consumer gets a second `@SpringBootApplication` in package `example.shop`. Keep it in plain `src/test`. (NC, follows from [7], [20])

## Open: only a try can tell (S8 "a slice starts alone with its own configuration")

Trial S8 has answered the six questions below: [`s8-slice-starts-alone`](../s8-slice-starts-alone/).

Taken from S7's result, not asked again: whether Modulith sees exactly one module from a per-slice test application, per-module Flyway inside the slice, and the `@ServiceConnection` container. S8 asks only what starting alone adds:

1. Starting: does `./gradlew :checkout:bootTestRun` start `example.shop.TestCheckoutApplication` from checkout's `src/test`, with the main class set by `shop.slice`? Does a plain `JavaExec` task in `shop.slice`, without the Boot plugin in the slice, do the same?
2. With the Boot plugin in the slice, does `build` fail on `bootJar` without a main class? Does `bootJar.enabled = false` fix it? Does `app` still consume the slice jar normally (classifier `plain`)?
3. `event_publication` for a slice running alone: does option (c), `__root` in the shared `shared-schema` module, work, that is, does Flyway find `classpath:db/migration/__root` inside another jar? If not, option (b): put a test copy of `__root` in `shared-schema`'s `src/testFixtures/resources`, and keep `app`'s production `__root`; does a consumer's Flyway see it there? The check runs in payment started alone, because a publication row is written only for each matching transactional listener (`@TransactionalEventListener`, `@ApplicationModuleListener` included; `PersistentApplicationEventMulticaster` at tag 2.2.0): a test publishes checkout's `OrderPlaced` (from `checkout-api`) with Modulith's `Scenario.publish`, which runs in a transaction, waits until payment's listener has handled it, and `event_publication` must then hold one row with `completion_date` set.
4. Configuration: does `checkout.yml` in the slice, imported by `spring.config.import=classpath:checkout.yml` from the test application's `application.yml`, load? Inside `app`, with the same import line in `app`'s file, does `app`'s own value override it?
5. Does `app`'s classpath stay free of any `application.*` from slices, with the slice's test `application.yml` in `src/test/resources`? Checked by a test in `app` that asserts that `getResources` for `application.yml`, `application.yaml` and `application.properties` returns only `app`'s own files.
6. Does `app`'s full `ApplicationModules.verify()` still see two modules (`checkout`, `payment`) and one root? Do `shared-schema`'s classes (`example.sharedschema`) stay out of module detection, in `app` and in slice tests?

**S7 or merged?** Keep S8 separate and run it right after S7. S7 settles how a slice tests itself (its test application, `@DataJdbcTest`, `@ApplicationModuleTest`, Modulith's `Scenario`). S8 adds starting the slice as a running app: the start task, configuration import and where `event_publication` comes from. S7 can pass while S8 fails on Gradle, and a merged spike would hide which half failed. S7's test application class and container setup are S8's input.

## Choices and open questions

Answered by trial S8 ([`s8-slice-starts-alone`](../s8-slice-starts-alone/)):

- **Starting a slice alone** works with a test-only `@SpringBootApplication` in the slice's `src/test`, through `bootTestRun` or a plain `JavaExec` task; nothing bootable is in `src/main`.
- **Shared schema module:** `shared-schema` holds the `__root` migration and, in its test fixtures, the PostgreSQL configuration, and it works. Its classes live outside `example.shop` (package `example.sharedschema`), so Modulith never sees them as a module; test applications `@Import` the configuration. Moving a slice means the receiving app also has `shared-schema`. It holds no domain types, so it is not a shared kernel. It applies plain `java-library` and `java-test-fixtures`, not `shop.slice`. **This changes the build layout:** 9 Kotlin build files become 10.
- **Source of `event_publication`:** Flyway finds `__root` inside the other jar, so no copy is needed. Set `spring.modulith.events.jdbc.schema-initialization.enabled=false` explicitly everywhere, so that Flyway is the only DDL owner.

Still open:

1. **Slice configuration form.** (a) `@ConfigurationProperties("shop.<slice>")` with defaults in code; (b) a uniquely named `<slice>.yml` imported by the app; (c) an `EnvironmentPostProcessor` per slice (HM). Recommendation: (a) alone. Add (b) only when a real framework key cannot be defaulted in code; then moving a slice means adding its import line to the receiving app. Never `application.yml` in slice `src/main`. S8 showed that an imported file overrides the file that imports it.
2. **Start task.** (a) The Boot plugin in the slice, with `bootJar`/`bootBuildImage` off and `bootTestRun`'s main class set; this changes the build layout. (b) A plain `JavaExec` task in `shop.slice`; the layout stays (HM). S8 showed that both work.

## Sources (all read 2026-12-05)

1. https://docs.spring.io/spring-boot/reference/features/external-config.html (Boot 4.2.0)
2. https://docs.spring.io/spring-boot/how-to/application.html
3. https://docs.spring.io/spring-boot/reference/features/dev-services.html
4. https://docs.spring.io/spring-boot/gradle-plugin/running.html
5. https://docs.spring.io/spring-boot/gradle-plugin/reacting.html
6. https://docs.spring.io/spring-boot/gradle-plugin/packaging.html
7. https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html
8. https://docs.spring.io/spring-boot/reference/features/developing-auto-configuration.html
9. https://docs.spring.io/spring-boot/reference/using/structuring-your-code.html
10. https://github.com/spring-projects/spring-boot/issues/24688
11. https://github.com/spring-projects/spring-boot/issues/5422
12. https://docs.spring.io/spring-modulith/reference/fundamentals.html (Modulith 2.2.0)
13. https://docs.spring.io/spring-modulith/reference/testing.html
14. https://docs.spring.io/spring-modulith/reference/runtime.html
15. https://docs.spring.io/spring-modulith/reference/appendix.html
16. https://github.com/spring-projects/spring-modulith/discussions/151
17. https://github.com/spring-projects/spring-modulith/discussions/827
18. https://github.com/spring-projects/spring-modulith/issues/1607
19. https://github.com/spring-projects/spring-modulith/blob/2.2.0/spring-modulith-runtime/src/main/java/org/springframework/modulith/runtime/autoconfigure/SpringModulithRuntimeAutoConfiguration.java
20. https://github.com/spring-projects/spring-modulith/blob/2.2.0/spring-modulith-test/src/main/java/org/springframework/modulith/test/ModuleTestExecution.java
21. https://github.com/spring-projects/spring-modulith/blob/2.2.0/spring-modulith-runtime/src/main/java/org/springframework/modulith/runtime/SpringBootApplicationRuntime.java
22. https://github.com/spring-projects/spring-modulith/blob/2.2.0/spring-modulith-runtime/src/main/java/org/springframework/modulith/runtime/flyway/SpringModulithFlywayMigrationStrategy.java
23. https://github.com/spring-projects/spring-modulith/blob/2.2.0/spring-modulith-events/spring-modulith-events-jdbc/src/main/java/org/springframework/modulith/events/jdbc/JdbcEventPublicationAutoConfiguration.java
24. https://repo1.maven.org/maven2/org/springframework/modulith/spring-modulith-events-jdbc/2.2.0/spring-modulith-events-jdbc-2.2.0.jar
25. https://github.com/spring-projects/spring-modulith/tree/2.2.0/spring-modulith-runtime/src/main/resources/META-INF/spring
26. https://docs.gradle.org/current/userguide/java_testing.html (Gradle 9.9.3)
27. https://docs.gradle.org/current/userguide/sharing_build_logic_between_subprojects.html
28. https://github.com/spring-projects/spring-boot/issues/47309
29. Spike S2, https://github.com/fencedslices/spikes-java/pull/2 (README, result 4), run 2026-12-05

## Trial

S8, a slice starts alone: [`s8-slice-starts-alone`](../s8-slice-starts-alone/).
