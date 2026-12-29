# S1: The planned Gradle layout

## Question

Does the planned Gradle layout work? The layout is:
- one included `build-logic` build with two precompiled convention plugins, `shop.slice` and `shop.app`;
- a version catalog;
- an `app` subproject holding the `@SpringBootApplication` class in the base package `example.shop`;
- three slice subprojects, `checkout`, `payment` and `shipping`. Each holds one direct sub-package (`example.shop.checkout`, ...) with one small public class and one class in an `internal` sub-package.

Sub-questions:
1. How many Kotlin build files does it take? Can `app` apply `id("org.springframework.boot")` directly, so `shop.app` can be dropped (8 files)?
2. How many lines does reading the version catalog take inside the precompiled plugins?
3. Does `ApplicationModules.of(ShopApplication.class).verify()` in `app`'s tests see all three slices? Does it fail when `payment` uses a class from `example.shop.checkout.internal`?
4. Can an `@ApplicationModuleTest` for `checkout` run from `app/src/test/java/example/shop/checkout/`? And with `@ApplicationModuleTest(module = "checkout")` from another package?
5. With the configuration cache on, is it reused on the second `check`, with no problems reported?
6. Does the packaged jar (`java -jar`) detect the modules from the nested slice jars?
7. Does one test task per JUnit tag work cleanly in the convention plugin, compared with the JVM Test Suite plugin?

## Research note

From the blueprint's research, dated 2026-12-05:
- [`r8-gradle-layout.md`](../research/r8-gradle-layout.md), "Open: only a try can tell" (the 8-file layout, the configuration cache);
- [`r3-migrations-and-modules.md`](../research/r3-migrations-and-modules.md), R3b and "Open: only a try can tell" (`verify()` from `app`, module tests, the packaged jar and GH-1556).

## Versions tried

| Tool | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | Latest release on 2026-12-05; the shared wrapper at the repository root |
| Java toolchain | 25 | The blueprint's Java version; latest LTS |
| Spring Boot (Gradle plugin and BOM) | 4.2.0 | Latest release on the Gradle Plugin Portal and Maven Central on 2026-12-05 |
| Spring Modulith (BOM) | 2.2.0 | Latest release on Maven Central on 2026-12-05; the version the research read |
| JUnit, AssertJ | The versions Spring Boot 4.2.0 manages | Taken from Boot's BOM, so they are not pinned here |

The Boot BOM is a Gradle platform (`platform(SpringBootPlugin.BOM_COORDINATES)`), not the dependency-management plugin. The Modulith BOM is a platform too. Spring Boot does not manage Modulith's version.

## Files

```
settings.gradle.kts                                  includes build-logic and the four subprojects
gradle.properties                                    configuration cache and build cache on
gradle/libs.versions.toml                            Java, Boot and Modulith versions
build-logic/settings.gradle.kts                      imports ../gradle/libs.versions.toml
build-logic/build.gradle.kts                         kotlin-dsl; Spring Boot Gradle plugin as a dependency
build-logic/src/main/kotlin/shop.slice.gradle.kts    java-library, toolchain, BOMs, JUnit, tag tasks
build-logic/src/main/kotlin/shop.app.gradle.kts      shop.slice plus the Spring Boot plugin
checkout/, payment/, shipping/build.gradle.kts       plugins { id("shop.slice") }
app/build.gradle.kts                                 plugins { id("shop.app") }, the slices, starters
```

About 370 lines are written by hand, including the Java classes and tests (counted 2026-12-07).

## Results

Run on 2026-12-05 on macOS with OpenJDK 25.0.2.

### 1. File count: 9 works; 8 works only with a workaround

**9 Kotlin files work as planned.** They are the 7 `.gradle.kts` files in the root, the subprojects and `build-logic`, plus the 2 precompiled plugins. The root has no `build.gradle.kts`. `gradle/wrapper` is not needed in the spike folder because the shared wrapper at the repository root is used.

**8 files: `id("org.springframework.boot")` without a version does not work.** The plugin is on build-logic's classpath, but Gradle does not look there. I deleted `shop.app.gradle.kts` and put `id("shop.slice")` and `id("org.springframework.boot")` in `app/build.gradle.kts`:

```
./gradlew --project-dir s1-gradle-layout check bootJar
Plugin [id: 'org.springframework.boot'] was not found in any of the following sources:
- Gradle Core Plugins (plugin is not in 'org.gradle' namespace)
- Included Builds (No included builds contain this plugin)
- Plugin Repositories (plugin dependency must include a version number for this source)
BUILD FAILED in 2s
```

**Manual try** (2026-12-05) for the 8-file failure above and the two workarounds below: each needs a different set of build files, so CI, which builds the 9-file layout, cannot run them. Two workarounds make 8 files build. Both passed `check bootJar`:
- `apply(plugin = "org.springframework.boot")` below `plugins { id("shop.slice") }`. This works because applying `shop.slice` puts build-logic's classpath, Boot plugin included, on `app`'s classpath. But it is the legacy `apply` form that Gradle advises against.
- `id("org.springframework.boot") version "4.2.0"` in the `plugins {}` block. The version is only a marker here: with `version "4.1.0"`, `./gradlew --project-dir s1-gradle-layout app:buildEnvironment` shows `spring-boot-gradle-plugin:4.1.0 -> 4.2.0`. Gradle silently takes build-logic's version, so the number in `app` can drift from the real one without any error.

Verdict: keep `shop.app` (9 files). It costs one 4-line file and avoids both the legacy form and a misleading second version number.

### 2. Reading the version catalog in precompiled plugins: works, 1 line plus one call per use

`shop.slice` takes one line to get the catalog:

```kotlin
val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
```

and then one expression per value read: `libs.findVersion("java").get().requiredVersion` and `libs.findLibrary("spring-modulith-bom").get()`. So it took 3 lines in all. `shop.app` reads nothing from the catalog: 0 lines. `build-logic/build.gradle.kts` uses the type-safe accessor `libs.spring.boot.gradle.plugin` after importing the catalog in `build-logic/settings.gradle.kts`. The Boot BOM needs no catalog entry, because `SpringBootPlugin.BOM_COORDINATES` takes its version from the plugin.

### 3. `verify()` from `app`: works

`ModulesTest` prints the modules Modulith finds in the slice jars on the test classpath, and `verify()` passes:

```
Detected module: checkout
Detected module: payment
Detected module: shipping
```

**A violation in `payment` itself is refused by the compiler.** I added a `CartTotals` field (from `example.shop.checkout.internal`) to `Payment`, then removed it again:

```
./gradlew --project-dir s1-gradle-layout :payment:compileJava
Payment.java:10: error: package example.shop.checkout.internal does not exist
BUILD FAILED in 10s
```

`payment` does not depend on `checkout`, so the Gradle dependency is the first fence and Modulith never sees the class. **Manual try** (2026-12-05): a test would have to compile a source file that must fail; spike S4 does that with the JDK's compiler API.

**`verify()` catches the violation when the code can compile.** `app` depends on all slices, so a class in package `example.shop.payment` inside `app` can compile against checkout's internals. `PaymentUsingCheckoutInternals` is such a class, in `app`'s test sources. By default `ApplicationModules.of(...)` skips test classes, so `ViolationTest` uses `ApplicationModules.of(ShopApplication.class, location -> true)` to include them. That filter is only for this spike, to make the violation visible; a real `verify()` keeps the default, so it does not check test sources. `verify()` then throws `Violations`:

```
Module 'payment' depends on non-exposed type example.shop.checkout.internal.CartTotals within module 'checkout'!
Method <example.shop.payment.PaymentUsingCheckoutInternals.total()> calls constructor <example.shop.checkout.internal.CartTotals.<init>()> in (PaymentUsingCheckoutInternals.java:12)
```

This test checks that the exception is thrown, so it passes and is kept. It also shows a gap: any class in `app` placed in a slice's package counts as part of that slice, and only `verify()` guards it, not the compiler.

### 4. `@ApplicationModuleTest` from `app`: works in both forms

Superseded on 2026-12-05 by a later choice: tests of one slice's logic live inside the slice's own code, not in `app`. Spike S7 (`s7-slice-tests`) shows how. The result below is kept as observed.

Both tests are tagged `module`. In each, the context holds `Checkout` and not `Payment`.
- `app/src/test/java/example/shop/checkout/CheckoutModuleTest.java` with plain `@ApplicationModuleTest`: passes. It finds `ShopApplication` by walking up the packages.
- `app/src/test/java/example/shop/moduletests/CheckoutByNameModuleTest.java` with `@ApplicationModuleTest(module = "checkout")`: passes.

### 5. Configuration cache: works

`gradle.properties` sets `org.gradle.configuration-cache=true`. The first `./gradlew --project-dir s1-gradle-layout check` ended with `Configuration cache entry stored.` The second run printed:

```
Reusing configuration cache.
BUILD SUCCESSFUL in 312ms
10 actionable tasks: 10 up-to-date
Configuration cache entry reused.
```

**Manual try** (2026-12-05) for the reuse: CI runs `check` once per job, so it never sees a second run. That no problem is reported is checked in CI, because Gradle fails the build on a configuration cache problem by default. `check --rerun-tasks` also printed `Reusing configuration cache.` and ran all tests. No configuration cache problems were reported. The first run wrote a Problems report, and it held only one entry, from this machine: `Invalid JVM installation` for a JAVA_HOME path without a `java` executable, found during toolchain detection. It does not come from the build, and the reused runs did not report it.

### 6. Packaged jar: works

```
./gradlew --project-dir s1-gradle-layout :app:bootJar
java -jar s1-gradle-layout/app/build/libs/app.jar --spring.modulith.runtime.verification-enabled=true
```

The jar holds `BOOT-INF/lib/checkout.jar`, `payment.jar` and `shipping.jar` (asserted by `PackagedAppTest` since 2026-12-07). On startup the run printed:

```
SpringModulithRuntimeAutoConfiguration : Spring Modulith application module verification completed successfully.
Started ShopApplication in 0.861 seconds (process running for 1.043)
Runtime module: checkout
Runtime module: payment
Runtime module: shipping
```

The `Runtime module` lines come from an `ApplicationRunner` in `ShopApplication` that reads `ApplicationModulesRuntime`. There was no `ClassNotFoundException`, so the problem reported in GH-1556 does not appear with 2.2.0 in this layout. The app has no web server, but the JVM did not exit by itself; a 60-second alarm stopped it (exit 142).

Re-run on 2026-12-07 to find the cause; **manual try** for the thread dump, which is read by hand. The tests below check its effect. A thread dump (`jcmd <pid> Thread.print`) a few seconds after start shows two non-daemon threads besides `DestroyJavaVM`:
- `pool-2-thread-1`, a `ScheduledThreadPoolExecutor` worker. It goes away with `--spring.modulith.moments.enabled=false`, so it belongs to `spring-modulith-moments`, which the core starter brings in.
- `task-1`, a worker of Spring Boot's task executor. Spring Modulith's runtime loads the module model on it in the background (ArchUnit's `PluginLoader` logs from `task-1`, and so does the verification). Boot lets idle executor threads time out after `spring.task.execution.pool.keep-alive`, 60 seconds by default.

| Run | Exits by itself |
|---|---|
| `java -jar app.jar` | no (stopped after 30 s) |
| `… --spring.modulith.moments.enabled=false` | yes, after 62 s |
| `… --spring.modulith.moments.enabled=false --spring.task.execution.pool.keep-alive=1s --spring.modulith.runtime.verification-enabled=true` | yes, after 2 s, with the same verification and `Runtime module` lines |

Since 2026-12-07 `PackagedAppTest` in `app` runs the first and the last row in CI: it starts the built jar with `java -jar` in its own JVM. With the defaults the process is still running after 20 seconds. With the three settings it exits with code 0 within 30 seconds, after logging the verification and the three `Runtime module` lines. The middle row stays a **manual try** (2026-12-07): it only shows which of the two threads remains, and the 60-second wait would slow every CI run without checking more than the other two rows do.

### 7. Test tags: works cleanly; keep tags over the JVM Test Suite plugin for now

`shop.slice` registers one `Test` task per tag (`moduleTest` for `module`), reusing the `test` source set's classes and classpath. `check` depends on each tag task, and `test` excludes those tags. That takes about 12 lines, uses only stable API, and works with the configuration cache. `app:test` ran `ModulesTest` and `ViolationTest`, and `app:moduleTest` ran the two module tests. The JVM Test Suite plugin is still incubating in Gradle 9.9.3, and by default each suite gets its own source set and folder (`src/<suite>/java`); this was read in Gradle's documentation, not tried (no check). That splits tests by folder rather than by tag, and module tests would need their own folder in `app`. It is worth looking at again once it is stable. I did not build it in this spike.

## Running it

```
./gradlew --project-dir s1-gradle-layout check
./gradlew --project-dir s1-gradle-layout :app:bootJar
java -jar s1-gradle-layout/app/build/libs/app.jar --spring.modulith.runtime.verification-enabled=true \
  --spring.modulith.moments.enabled=false --spring.task.execution.pool.keep-alive=1s   # exits by itself
```
