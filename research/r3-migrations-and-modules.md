# R3: Per-slice migrations, and Gradle subprojects as Spring Modulith modules

**Questions.** (a) How does each slice own its tables and run its own migrations without version clashes? (b) How do Gradle subprojects work as Spring Modulith modules?

## R3a. Answer: per-slice migrations

Spring Modulith 2.0 and later run **module-specific Flyway migrations** out of the box:
- Set `spring.modulith.runtime.flyway-enabled=true` and put each slice's scripts in `db/migration/<slice>/`.
- Each slice gets its own history table, `flyway_schema_history_<slice>`, so version numbers are scoped to the slice: V1 in `checkout` and V1 in `payment` do not clash.
- Shared scripts go to `db/migration/__root` and run first.
- Module tests run only the migrations of the modules in the test.

This support copies Spring Boot's single auto-configured Flyway and changes only the locations and the history table name. **So it fits option (b), one schema with tables named by slice.**

Option (a), one schema per slice with its own Flyway, needs hand-written Flyway beans. Defining any `Flyway` bean makes Spring Boot's Flyway auto-configuration back off, and Modulith's per-module support goes with it. A middle way is unconfirmed: keep Modulith's support and write schema-qualified DDL, with all history tables staying in the default schema.

### Options compared

| | (b) One schema, prefixed tables, Modulith Flyway | (a) Schema per slice, Modulith Flyway | (a) or (b) with own Flyway beans |
|---|---|---|---|
| Setup | One property and one folder per slice | Same, plus `CREATE SCHEMA` and schema-qualified DDL | One configuration class per slice |
| History table | One per slice, in the default schema | One per slice, all in the default schema | Free |
| Version clashes | None | None | None |
| Module tests | Only the active modules' migrations run | Same | Unconfirmed |
| Boot auto-configuration | Kept | Kept | Turned off |
| Documented | Yes, Modulith reference 2.0–2.2 | No | No |

### The `event_publication` table

**Corrected 2026-12-06.** This note first said the registry creates its table only when `spring.modulith.events.jdbc.schema-initialization.enabled=true`, and that the default is `false`. That was read in the configuration metadata of `spring-modulith-events-jdbc` 2.2.0, and it is wrong. Spike S2 ([pull request 2](https://github.com/fencedslices/spikes-java/pull/2), branch `spike/s2-modulith-flyway`) found that the nested `JdbcEventPublicationAutoConfiguration$JdbcEventPublicationSchemaCreationAutoConfiguration` is `@ConditionalOnProperty(..., havingValue = "true", matchIfMissing = true)`, so the initializer is **on when the property is unset**; the reference's property table also says `true`. In S2 it ran its script after Flyway. The script is all `CREATE ... IF NOT EXISTS`, so it changed nothing there, but Flyway was not the only thing managing the table. The initializer checks for an existing table only when `spring.modulith.events.jdbc.schema` is set, and that check looks for `EVENT_PUBLICATION` in upper case, which PostgreSQL does not store for the unquoted name in the shipped script. So "backs off when the table already exists" does not hold on PostgreSQL, and setting the property to `false` is the only real control.

So with option (b): the reference DDL goes into `db/migration/__root/V1__event_publication.sql`, so Flyway owns that table too, and the property is set to `false` explicitly.

### Checking that no foreign key crosses slices

The check is a JUnit test against PostgreSQL in Testcontainers, run after the migrations. It queries `pg_catalog` (not `information_schema`, which hides tables the current role does not own) and expects no rows:

```sql
SELECT c.conname, s.relname AS from_table, t.relname AS to_table
FROM pg_constraint c
JOIN pg_class s ON s.oid = c.conrelid
JOIN pg_class t ON t.oid = c.confrelid
WHERE c.contype = 'f'
  AND split_part(s.relname, '_', 1) <> split_part(t.relname, '_', 1)
```

A second query asserts that every table starts with `checkout_`, `payment_` or `shipping_`, except the Flyway history tables and `event_publication`.

### Known issues
- spring-modulith GH-1962 (open): module ids containing a dot are skipped silently. Keep slices as top-level packages.
- spring-modulith GH-1631 (open): Java-based migrations are not ordered per module. Use SQL migrations.

## R3b. Answer: Gradle subprojects as Modulith modules

This works without Modulith-specific setup:
- Each slice jar holds one direct sub-package of the shared base package.
- An `app` subproject holds the `@SpringBootApplication` class in the base package and depends on all slices.
- Modulith reads classes from jars on the classpath, so `ApplicationModules.of(ShopApplication.class).verify()` in `app`'s tests sees all three slices.

**Two consequences:**

1. **`@ApplicationModuleTest` needs the application class.** It walks up the packages from the test class to find it (read in the 2.2.0 source, `ModuleTestExecution`; the annotation's `module` and `classes` attributes are documented for tests outside a module package), and a slice's own test source set cannot see it. Module tests therefore live in `app/src/test/java/<base>/<slice>/`, or use `@ApplicationModuleTest(module = "checkout")`.

   The blueprint's spec does not do this: slice-only tests live in the slice, so that a slice can move to another application with its tests. Notes R9 and R10 show how that works with Modulith.
2. **The compile fence blocks event types.** If `payment` may not depend on `checkout`, `payment` cannot see `checkout`'s `OrderPlaced` class. Spring's in-process events are delivered by Java type, so one of these is needed:
   - an API subproject per slice holding only its public types, which consumers may depend on;
   - a shared events module;
   - per-consumer generated types, plus a translator in `app` that maps one into the other.

   This is a design choice.

## Sources
- Module-aware Flyway: https://docs.spring.io/spring-modulith/reference/runtime.html (2.2.0)
- Properties and the registry DDL: https://docs.spring.io/spring-modulith/reference/appendix.html (2.2.0)
- Registry schema creation (the docs say it backs off when tables exist; spike S2 shows it does not in the default setup): https://docs.spring.io/spring-modulith/reference/events.html (2.2.0)
- Correction source: `spring-modulith-events-jdbc-2.2.0.jar`, `JdbcEventPublicationAutoConfiguration` and `DatabaseSchemaInitializer` (read with `javap`), and the README of spike S2 ([pull request 2](https://github.com/fencedslices/spikes-java/pull/2), branch `spike/s2-modulith-flyway`)
- Strategy source: https://github.com/spring-projects/spring-modulith/blob/2.2.0/spring-modulith-runtime/src/main/java/org/springframework/modulith/runtime/flyway/SpringModulithFlywayMigrationStrategy.java
- Boot backs off on any `Flyway` bean: https://github.com/spring-projects/spring-boot/blob/v4.2.0/module/spring-boot-flyway/src/main/java/org/springframework/boot/flyway/autoconfigure/FlywayAutoConfiguration.java
- Test placement and bootstrap: https://docs.spring.io/spring-modulith/reference/testing.html (2.2.0); `ApplicationModuleTest` and `ModuleTestExecution` source at tag 2.2.0
- Module detection: https://docs.spring.io/spring-modulith/reference/fundamentals.html (2.2.0)
- PostgreSQL catalogue: https://www.postgresql.org/docs/current/catalog-pg-constraint.html
- Issues at https://github.com/spring-projects/spring-modulith/issues/: 1962, 1631, 1556 (runtime module detection in an executable jar, reported on 2.0.0)

## Open: only a try can tell
- Whether the packaged jar (`java -jar`) detects modules and runs per-module migrations (GH-1556 was reported on 2.0.0).
- Whether `verify()` from `app` lists all three slices.
- Whether a slice split over an API jar and an implementation jar counts as one module.

## Choices

One schema, tables named by slice, Spring Modulith's per-slice migrations, and the foreign-key and naming check above, because Spring Modulith supports that setup out of the box. The check is a test we write ourselves, a small JUnit test with plain SQL against PostgreSQL's catalogue. It uses only what the database provides, but it is still our own check.
