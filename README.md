# Spikes for Java

Small, separate tries of one option each, made before the option goes into the Fenced Slices blueprint. This repository holds the Java spikes; other languages may get their own. A spike answers one question that reading the documentation could not settle, for example "does this Gradle plugin run with the configuration cache on Gradle 9.9.3?".

## Rules

- One folder per spike, with its own build, so spikes never affect each other.
- Each spike's `README.md` states:
  - the question;
  - the research note it comes from, and the date of that research;
  - the versions tried, and why: for example "latest release on Maven Central on 2026-12-05", "the version Spring Boot 4.2.0 manages", or "the last version that supports Gradle 9";
  - the result: works, works with a workaround, or does not work, with what was observed;
  - the date the spike was run.
- Tests assert the observed behaviour, including a failure. A spike whose answer is "does not work" has a test that passes while it still does not work, so CI stays green and shows when the answer changes.
- Every answer is backed by an automatic check that runs in CI. Where that is not possible, the README labels the answer **manual try**, says what was done, on which date, and why it cannot be automated.
- Each review checks the spike's `README.md` against its code, so the two do not drift apart.
- After a rebase or move, the pull request body names the final head that was reviewed.
- Code comments say in plain words what the code does or guards, and only when needed. They never refer to a spike's question numbers, research notes or reviews; the spike's `README.md` maps each question to its test.
- A spike is as small as its question allows; split spikes by question, not by line count. It is not blueprint code. The blueprint is written from the spike's result.
- Spikes are kept after they are answered. When a newer version of a library or plugin comes out, re-running the spike shows whether the answer changes, and whether a better way can replace an older one.

## Running a spike

Each spike is its own Gradle build in a folder named `sN-topic`, run with the shared wrapper: `./gradlew --project-dir s1-gradle-layout check`. It needs JDK 25, and Docker for spikes that use Testcontainers. CI runs every spike on each pull request and once a week. Dependabot is set up to propose version updates for the shared wrapper (through the empty root build, which exists only for that) and for each spike's build, so a new version re-runs the spike; no such update has been seen yet.

## Spikes

- [`s1-gradle-layout`](s1-gradle-layout/): does the planned Gradle layout (included `build-logic`, two convention plugins, version catalog, one subproject per slice) work with Spring Modulith? Works with 9 Kotlin files; 8 only with a workaround.
- [`s2-modulith-flyway`](s2-modulith-flyway/): does Spring Modulith 2.2's module-aware Flyway give each slice its own migrations and history in one schema? Works with a workaround: set the event registry's schema initialization to `false` and add `spring-modulith-runtime`.
- [`s3-openapi-swagger`](s3-openapi-swagger/): does contract-first HTTP work on Spring Boot 4.2, with OpenAPI Generator making the interface and models and Swagger UI showing the committed file? Works; the generated code needs springdoc's annotations.
- [`s4-event-classes`](s4-event-classes/): do event classes generated from an AsyncAPI document and JSON Schema work as Spring Modulith events across a compile fence? Works; generator settings leave out the setters and the generator rule from S14 makes the constructor copy its lists, so nobody can change an event after publishing, except for a list inside a list, and a map when a schema allows further properties.
- [`s5-oasdiff`](s5-oasdiff/): does the oasdiff GitHub Action catch a breaking change in an OpenAPI 3.1 contract? Works, with a guard for a contract that does not exist on `main` yet. Not a Gradle build: it runs as its own workflow.
- [`s6-cucumber-journey`](s6-cucumber-journey/): can acceptance tests be Cucumber features, a journey across slices against the whole application and a slice's own features against the slice started alone? Works with workarounds: a slice without the Boot plugin needs `-parameters`, and events from an HTTP request are checked in the publication registry, not with `ApplicationEvents`. A scenario cleanup hook in the shared test fixtures waits for every event publication, then empties the tables the migrations did not fill.
- [`s7-slice-tests`](s7-slice-tests/): can a slice's own tests (`@DataJdbcTest`, `@ApplicationModuleTest` with `Scenario`) live inside the slice's own code, with a test-only `@SpringBootApplication`? Works; only cross-slice tests stay in `app`.
- [`s8-slice-starts-alone`](s8-slice-starts-alone/): can a slice start alone with its own configuration, while the application still starts all slices? Works with a workaround: an imported configuration file overrides the importing one, so the application's own values go in a later document. A plain `@DataJdbcTest` in a slice runs the shared event-table migration with the slice's own; the event registry stays out of it. A scheduled job keeps a slice started alone running; the job goes in `app`, and `spring.threads.virtual.enabled=true` is the one property that lets a slice with its own job exit.
- [`s9-event-resubmission`](s9-event-resubmission/): does Spring Modulith 2.2 mark stuck event publications failed, send them again from a scheduled job, and abandon them after N attempts? Works with workarounds: the job calls `applyAbandonPolicy()` before `resubmit`, or a hanging listener is sent again forever, and the application needs its own `@EnableScheduling`. A hanging listener holds a thread per attempt, so listeners need a bounded run time. The listener's effect happens once under double delivery, restarts and two instances (which can send a publication twice) when it is written with `ON CONFLICT DO NOTHING` on a unique key, and `staleness.processing` must exceed the wait for a thread plus the slowest listener run.
- [`s10-list-from-own-table`](s10-list-from-own-table/): can a slice serve an always-correct list from its own table with Spring Data JDBC and Spring Modulith only, without its own event-position machinery? Works: the own list needs no position code; a copy in another slice is written by key with the row's `@Version` as guard, and a screen waits for the key and version its write returned, or asks the publication registry whether all of the caller's own committed writes are copied. A position counter is still needed for a reader that fetches only rows newer than the newest it has seen, and for a global "caught up as of T" across everyone's writes, because creation order is not commit order.
- [`s11-keep-or-delete-per-slice`](s11-keep-or-delete-per-slice/): can each slice choose whether its completed event publications are deleted or kept for a retention time? Works with a workaround: the completion mode is global, so one scheduled purge, `EventPublicationsPurge`, applies a retention per module.
- [`s12-only-events-cross`](s12-only-events-cross/): can Spring Modulith and the Gradle module layout enforce that slices use only each other's events, also when two slices listen to each other and when a slice is tested alone? Works with nothing declared: each slice keeps its events in a package beside its own (`example.shop.checkoutevents` next to `example.shop.checkout`), which Modulith sees as an ordinary module, cycle check included. Three ArchUnit rules run through `verify()` keep everything but events out of the events packages, each slice's base package empty, and every slice closed; the price is that no slice name may end in "events". A slice that depends only on the other slices' events modules cannot compile against the rest. Events in the slice's base package fail with a cycle once two slices listen to each other. HTTP calls and SQL between slices are not visible to either: review only.
- [`s14-generated-code-changes`](s14-generated-code-changes/): can jsonschema2pojo itself make generated event classes that nobody can change, a constructor that copies each list and a private constructor without parameters, instead of a regular expression on the written files? Works with a workaround: an own `RuleFactory` from an included build changes the code model, and the build file declares the rule as an input of the generate task, or a changed rule is not picked up. Unlike the regular expression, other line breaks in the generated text cannot break it.

The spikes come from the "Open: only a try can tell" sections of the research notes.

## Research notes

The notes behind the spikes, with their options and sources, are in [`research/`](research/).
