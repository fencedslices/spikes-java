# S2: Per-slice Flyway migrations with Spring Modulith 2.2

## Question

Does Spring Modulith 2.2's module-aware Flyway support give each slice its own migrations in one shared schema, as the owner decided: one schema, tables named by slice, one migration history per slice?

Sub-questions:
1. Does the whole application start against PostgreSQL, with one history table per slice and the slices' V1 scripts not clashing?
2. Does an `@ApplicationModuleTest` for one slice run only `__root` and that slice?
3. Can a test of the database catalogue catch a cross-slice foreign key and a table without a slice prefix?
4. Does the event registry's own schema initialization stay off, so Flyway alone owns `event_publication`?
5. Does it all work from the packaged jar (`java -jar`)?

**Overall result: works with a workaround.** Set `spring.modulith.events.jdbc.schema-initialization.enabled=false` explicitly (see 4), and add `spring-modulith-runtime` (see Surprises).

## Where it comes from

The blueprint's research note R3, `docs/research/r3-migrations-and-modules.md` in the blueprint repository (private for now), part R3a "per-slice migrations" and its "Open: only a try can tell" list. Research dated 2026-12-05.

## Run on

2026-12-05, re-run 2026-12-07; macOS, JDK 25.0.2, Docker Desktop. Command:

```
./gradlew --project-dir s2-modulith-flyway check
```

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository. |
| Java toolchain | 25 | The blueprint's Java version. |
| Spring Boot | 4.2.0 | Latest release on 2026-12-05. Used as a Gradle platform (`platform(SpringBootPlugin.BOM_COORDINATES)`). |
| Spring Modulith | 2.2.0 | Latest release on 2026-12-05; the release R3 read. Imported with its BOM, `spring-modulith-bom`. |
| Flyway | 12.11.0 | The version Spring Boot 4.2.0 manages, through `spring-boot-starter-flyway` plus `org.flywaydb:flyway-database-postgresql`. |
| PostgreSQL JDBC driver | 42.7.14 | The version Spring Boot 4.2.0 manages. |
| Testcontainers | 2.0.5 | The version Spring Boot 4.2.0 manages, so no version is written in the catalog. Connected with `@ServiceConnection`. |
| PostgreSQL server | `postgres:18-alpine` | The newest major Flyway 12.11.0 has verified. With `postgres:19-alpine` (newest image) every Flyway run logs `WARN ... Using PostgreSQL 19.0 which is newer than the version Flyway has been verified with. The latest verified version of PostgreSQL is 18.` Migrations still worked on 19. |

## Layout

One Gradle module. Base package `example.shop`, slice packages `checkout`, `payment`, `shipping`, each holding one `@Service`.

```
src/main/resources/application.properties   spring.modulith.runtime.flyway-enabled=true
src/main/resources/db/migration/__root/V1__event_publication.sql
src/main/resources/db/migration/checkout/V1__checkout_order.sql
src/main/resources/db/migration/payment/V1__payment_charge.sql
src/main/resources/db/migration/shipping/V1__shipping_shipment.sql
src/test/resources/db/migration/billing/V1__billing_invoice.sql   a folder that matches no module (see Surprises)
```

`V1__event_publication.sql` is copied from the Spring Modulith 2.2.0 reference, appendix "Database schemas", PostgreSQL, current (non-legacy) schema. The same text ships in `spring-modulith-events-jdbc-2.2.0.jar` as `schemas/v2/schema-postgresql.sql`.

Dependencies: `spring-boot-starter-jdbc`, `spring-boot-starter-flyway`, `spring-modulith-starter-core`, `spring-modulith-starter-jdbc` (the event publication registry), and `spring-modulith-runtime` (see Surprises: the starters do not bring it).

Each test application context gets its own PostgreSQL container (`PostgresContainer`, a `@TestConfiguration` with a `@ServiceConnection` bean), so every context starts from an empty database. `FullStartupTests` and `CatalogueTests` have the same configuration, so Spring's test context cache gives them one shared context and one database.

Superseded on 2026-12-05 by the owner's decision test-location: tests of one slice's logic, such as the checkout module test here, live inside the slice's own code. Spike S7 (`s7-slice-tests`) shows how. This spike is one Gradle module, and its results are kept as observed.

## Results

### 1. Startup against PostgreSQL: history tables, and the three V1 scripts. Works.

`FullStartupTests` starts the whole application. Tables in `public` afterwards:

```
S2 tables after full startup: [checkout_order, event_publication, flyway_schema_history, flyway_schema_history_checkout, flyway_schema_history_payment, flyway_schema_history_shipping, payment_charge, shipping_shipment]
```

Four history tables: `flyway_schema_history` for `__root`, and one `flyway_schema_history_<slice>` per slice. The three V1 scripts run without clashing, each recorded in its own history:

| History table | Rows (`version description`) |
|---|---|
| `flyway_schema_history` | `1 event publication` |
| `flyway_schema_history_checkout` | `0 << Flyway Baseline >>`, `1 checkout order` |
| `flyway_schema_history_payment` | `0 << Flyway Baseline >>`, `1 payment charge` |
| `flyway_schema_history_shipping` | `0 << Flyway Baseline >>`, `1 shipping shipment` |

The baseline rows are explained under 6. Order in the log (**manual try**, 2026-12-05, see Surprises): `__root`, then `checkout`, `payment`, `shipping`:

```
o.f.core.internal.command.DbMigrate : Migrating schema "public" to version "1 - event publication"
o.f.c.i.s.JdbcTableSchemaHistory    : Creating Schema History table "public"."flyway_schema_history_checkout" with baseline ...
o.f.core.internal.command.DbBaseline: Successfully baselined schema with version: 0
o.f.core.internal.command.DbMigrate : Migrating schema "public" to version "1 - checkout order"
... the same for payment, then shipping
```

### 2. `@ApplicationModuleTest` for `checkout` only. Works: only `__root` and `checkout` run.

`checkout/CheckoutModuleTests` (bootstrap mode STANDALONE, its own empty PostgreSQL):

```
Bootstrapping @org.springframework.modulith.test.ApplicationModuleTest for Checkout in mode STANDALONE (class example.shop.ShopApplication)…
S2 tables in checkout module test: [checkout_order, event_publication, flyway_schema_history, flyway_schema_history_checkout]
```

No `payment_charge`, no `shipping_shipment`, and no history tables for those slices.

### 3. The catalogue test. Works: passes on the migrated schema and catches both kinds of fault.

`CatalogueTests` queries `pg_catalog` in the current schema. It takes the slice names from `ApplicationModules.of(ShopApplication.class)`, so a new slice needs no change to the test. A violation is a foreign key whose two tables have different first name parts (the query from R3), or a table whose name does not start with `checkout_`, `payment_` or `shipping_`; names starting with `flyway_schema_history` or `event_publication` are allowed.

- `migratedSchemaHasNoViolations` passes: no rows.
- `catchesCrossSliceForeignKeyAndUnprefixedTable` opens a transaction, creates `payment_refund` with `order_id REFERENCES checkout_order (id)` and a table `refund_note`, runs the same check, then rolls back. PostgreSQL DDL is transactional, so the bad tables never outlive the test and no extra migration file is needed. Output:

```
S2 catalogue violations found: [foreign key payment_refund_order_id_fkey links payment_refund to checkout_order, table refund_note has no slice prefix]
```

After the rollback the test runs the check again and finds nothing.

### 4. Does the registry's own schema initialization stay off? Does not work as R3 expected. Works with a workaround: set the property to `false`.

R3 says `spring.modulith.events.jdbc.schema-initialization.enabled` defaults to `false`, from the configuration metadata. The sources disagree, and the code wins:

- `META-INF/spring-configuration-metadata.json` in `spring-modulith-events-jdbc-2.2.0.jar`: `"defaultValue": false`.
- Reference 2.2.0, appendix property table: default `true`.
- The code, `org.springframework.modulith.events.jdbc.JdbcEventPublicationAutoConfiguration$JdbcEventPublicationSchemaCreationAutoConfiguration` in `spring-modulith-events-jdbc-2.2.0.jar` (read with `javap -v`): `@ConditionalOnProperty(name = "spring.modulith.events.jdbc.schema-initialization.enabled", havingValue = "true", matchIfMissing = true)`, and `@AutoConfiguration(afterName = FlywayAutoConfiguration, LiquibaseAutoConfiguration)`.

So with the property left unset the initializer is **on**. `EventPublicationOwnershipTests` leaves it unset and logs `org.springframework.jdbc.datasource.init` at debug level:

```
S2 initializer beans: 1, Flyway root V1 at log offset 3617, registry script at log offset 8894
o.f.core.internal.command.DbMigrate : Migrating schema "public" to version "1 - event publication"
... checkout, payment, shipping ...
o.s.jdbc.datasource.init.ScriptUtils : Executing SQL script from class path resource [org/springframework/modulith/events/jdbc/schemas/v2/schema-postgresql.sql]
o.s.jdbc.datasource.init.ScriptUtils : Executed SQL script from class path resource [org/springframework/modulith/events/jdbc/schemas/v2/schema-postgresql.sql] in 3 ms.
```

The bean `databaseSchemaInitializer` exists, and it runs its script after all Flyway migrations. Nothing stopped it: in 2.2.0 `DatabaseSchemaInitializer` (read with `javap` on 2026-12-06) checks for an existing table only when `spring.modulith.events.jdbc.schema` is set, and that check looks for `EVENT_PUBLICATION` in upper case, which PostgreSQL does not store for the unquoted name in the shipped script. With no schema set, as here, there is no check at all, but the script is all `CREATE ... IF NOT EXISTS`, so it changes nothing here and Flyway's V1 is what created the table. It is harmless in this setup, but Flyway is not the only owner: if the Flyway DDL ever differs from the shipped one (an extra index, another name), the registry's script fills the gap silently.

Workaround: set `spring.modulith.events.jdbc.schema-initialization.enabled=false` explicitly. `SchemaInitializationOffTests` does that and shows no `DatabaseSchemaInitializer` bean, with `event_publication` created by Flyway alone (`flyway_schema_history`: `1 event publication`). This spike's `application.properties` leaves the property unset on purpose, to show that unset means on; the blueprint should set `false`.

### 5. Packaged jar with `java -jar`. Works.

**Manual try** (2026-12-05), with the commands below. It needs a PostgreSQL container and the jar started outside the test JVM; no test does that in this spike.

```
./gradlew --project-dir s2-modulith-flyway bootJar
docker run -d --rm --name s2-pg -e POSTGRES_PASSWORD=spike -p 55432:5432 postgres:18-alpine
java -jar s2-modulith-flyway/build/libs/s2-modulith-flyway.jar \
  --spring.datasource.url=jdbc:postgresql://localhost:55432/postgres \
  --spring.datasource.username=postgres --spring.datasource.password=spike
docker exec s2-pg psql -U postgres -c '\dt'
docker stop s2-pg   # --rm removes the container
```

The jar found all three modules and ran every per-module migration, with the same log lines as in 1 and `Started ShopApplication in 2.302 seconds`. `\dt` listed the same eight tables, and the histories held the same rows as the table in 1. A second start against the same database logged `Schema "public" is up to date. No migration necessary.` four times. GH-1556 (module detection in an executable jar, reported on 2.0.0) does not show on 2.2.0 here.

The process did not exit after startup although it has no web server; it was stopped with `kill`. `jstack` showed the non-daemon thread `pool-2-thread-1`. Spike S1 found the full cause in the same setup: `pool-2-thread-1` belongs to `spring-modulith-moments` (`spring.modulith.moments.enabled=false` removes it), and `task-1`, Boot's task executor, which runs Modulith's module loading, stays for its 60-second keep-alive.

### 6. Surprises

- **`spring-modulith-runtime` is not in the starters.** `spring-modulith-starter-core` and `spring-modulith-starter-jdbc` do not bring it, and without it `flyway-enabled=true` does nothing. **Manual try** (2026-12-05) for what happens without it, because it needs a different build: the failure is loud, not silent: plain Boot Flyway scans `db/migration` with its sub-folders and stops with `FlywayException: Found more than one migration with version 1`. Add `runtimeOnly("org.springframework.modulith:spring-modulith-runtime")`, as the runtime chapter of the reference says.
- **Baseline rows in each slice history.** Spring Modulith builds each module's Flyway from Boot's configuration and sets `table(<table>_<module>)`, `baselineVersion("0")` and `baselineOnMigrate(true)` (read in `SpringModulithFlywayMigrationStrategy$SpringModulithFlywayCustomizer`, 2.2.0, with `javap -c`). The schema is never empty when a slice runs (`__root` ran first), so each slice history starts with `0 << Flyway Baseline >>`. Consequences: a slice script numbered `V0` would be skipped, and Boot's `spring.flyway.baseline-*` settings reach only `__root`. Start slice scripts at `V1`.
- **A migration folder whose name matches no module is skipped without any message.** The test resources hold `db/migration/billing/V1__billing_invoice.sql`, and there is no `billing` package. Spring Modulith runs no Flyway for it, and `billing_invoice` is never created (`FullStartupTests.aMigrationFolderWithNoMatchingModuleIsSkipped`, which also checks that the file is on the class path). That nothing is logged about it is a **manual try** (2026-12-07, default log level): the shared test context may start in another test class, so this test cannot capture the startup log. The same code path runs in production, so a typo in a slice's folder name would leave its tables missing there too.
- **`__root` uses Boot's settings unchanged.** It ran on the empty schema, logged `All configured schemas are empty; a baseline marker will not be added`, and has no baseline row. The missing baseline row is asserted by `FullStartupTests`; the log line is a **manual try** (2026-12-05), read in the log.
- **Order.** `__root` first, then the modules. **Manual try** (2026-12-05): seen in the log. No test asserts it yet; one could compare log offsets, as `EventPublicationOwnershipTests` does for the registry script. With no dependencies between the slices they ran `checkout`, `payment`, `shipping`. The reference says modules run in the order of their dependencies; this spike has none, so that order was not tested.
- **The registry initializer default** (see 4): the metadata says `false`, the code and the reference table say `true`.
- **PostgreSQL 19** gives a Flyway warning on every Flyway instance (four per startup); see the versions table. **Manual try** (2026-12-05): CI runs PostgreSQL 18 only.
- No other warnings in the log apart from the JDK's notice that Mockito loads a Java agent dynamically during tests. **Manual try** (2026-12-05 and 2026-12-07), read in the log; no check fails on a warning.

## Tests

| Test | Sub-question |
|---|---|
| `FullStartupTests` | 1, and the skipped folder in Surprises |
| `checkout/CheckoutModuleTests` | 2 |
| `CatalogueTests` | 3 |
| `EventPublicationOwnershipTests`, `SchemaInitializationOffTests` | 4 |

Sub-question 5 is a manual try (see 5). No test is disabled. Re-run on 2026-12-07: 7 tests, all pass.
