# R8: A Gradle layout with as few Kotlin build files as possible

**Question.** Which Gradle layout for one module per slice follows Gradle's own best practices with the fewest Kotlin build files?

## Answer

Use one included `build-logic` build with two small convention plugins (`shop.slice` and `shop.app`), plus a version catalog. Each slice's build file applies one plugin and lists its dependencies, which takes about 3 to 6 lines. That is **9 Kotlin files**, and the root has no `build.gradle.kts`.

This is the smallest layout Gradle's best-practice pages still call good practice:
- Configuring all subprojects from the root (`subprojects {}`) saves 3 files, but Gradle calls it "an improper way to share build logic", and it is not allowed with Isolated Projects.
- Gradle's declarative build files (`.dcl`) are still experimental and have no Spring Boot support.

## Options compared

| Option | Kotlin files | Gradle's stance (9.9.3) |
|---|---|---|
| `build-logic` included build, 2 convention plugins | 9 | Recommended ("Favor build-logic", "Use convention plugins") |
| `buildSrc` instead of `build-logic` | 8 | Allowed; any change to `buildSrc` makes the whole build out of date |
| Root `subprojects {}` / `allprojects {}` | 6 | "Improper"; couples projects; not allowed with Isolated Projects |
| Declarative Gradle (`.dcl`) | — | Experimental; no compatibility guaranteed; no Spring Boot project type |

## Expected files

```
settings.gradle.kts                  includes build-logic and the subprojects; repositories
gradle.properties                    configuration cache and build cache on
gradle/libs.versions.toml            versions, libraries, plugins
gradle/wrapper/gradle-wrapper.properties   9.9.3 with distributionSha256Sum
build-logic/settings.gradle.kts      reads ../gradle/libs.versions.toml
build-logic/build.gradle.kts         kotlin-dsl; Spring Boot Gradle plugin as a dependency
build-logic/src/main/kotlin/shop.slice.gradle.kts   java-library, toolchain 25, Boot and Modulith BOMs, JUnit
build-logic/src/main/kotlin/shop.app.gradle.kts     shop.slice plus the Spring Boot plugin
checkout/build.gradle.kts            plugins { id("shop.slice") } and dependencies
payment/build.gradle.kts
shipping/build.gradle.kts
app/build.gradle.kts                 plugins { id("shop.app") } and the slices
```

If R3b's API subprojects or R7c's UI subprojects are added, each adds a 3-line build file.

## Details
- **Version catalog.** `build-logic` does not inherit it; import it in `build-logic/settings.gradle.kts`. Inside a convention plugin, read it with `VersionCatalogsExtension`. The `plugins {}` block of a precompiled plugin cannot read the catalog.
- **Spring Boot BOM.** Use it as a Gradle platform (`platform(SpringBootPlugin.BOM_COORDINATES)`). Spring Boot says native BOM support "will likely result in faster builds" than the dependency-management plugin.
- **Test kinds.** JUnit tags with `useJUnitPlatform { includeTags(...) }` are stable. The JVM Test Suite plugin is Gradle's recommended way to split tests by purpose, but it is still incubating, and each suite needs its own source folder. This can replace a hand-written task loop.
- **Configuration cache.** It is "the preferred mode of execution" since Gradle 9.0, but not on by default. Turn it on in `gradle.properties`.
- **Wrapper.** Validate the distribution with `distributionSha256Sum`, set through `./gradlew wrapper --gradle-version 9.9.3 --gradle-distribution-sha256-sum <sha>`.

## Sources
- https://docs.gradle.org/current/userguide/best_practices_index.html and best_practices_structuring_builds.html (9.9.3)
- https://docs.gradle.org/current/userguide/sharing_build_logic_between_subprojects.html (9.9.3): cross-project configuration is "improper"
- https://docs.gradle.org/current/userguide/isolated_projects.html (9.9.3)
- https://docs.gradle.org/current/userguide/version_catalogs.html and implementing_gradle_plugins_precompiled.html (9.9.3)
- https://docs.gradle.org/current/userguide/jvm_test_suite_plugin.html and java_testing.html (9.9.3)
- https://docs.gradle.org/current/userguide/configuration_cache.html and best_practices_security.html (9.9.3)
- https://declarative.gradle.org/ and https://github.com/gradle/declarative-gradle/blob/main/docs/ROADMAP.md
- https://docs.spring.io/spring-boot/gradle-plugin/managing-dependencies.html (4.2.0)

## Open: only a try can tell
- Whether `app` can apply the Spring Boot plugin directly, which would remove `shop.app` and bring the count to 8.
- Whether the Spring Boot plugin and our convention plugins run cleanly with the configuration cache.
