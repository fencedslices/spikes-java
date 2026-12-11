# s11: Keep or delete finished event publications, per slice

Run on 2026-12-11, macOS, JDK 25.0.2, Docker 29.5.2, and in CI (ubuntu-latest, JDK 25).

## Question

Can each slice choose by configuration whether its finished (completed) event publications are deleted, or kept for a retention time (for audit), with Spring Modulith's own features and the least own code? Events carry minimal data. A slice here is an application module in Spring Modulith's sense: a direct sub-package of the application's package (`billing`, `mailing`, `ordering`).

An abandoned publication is one that failed `spring.modulith.events.resubmission.abandon-after-attempts` times and is no longer resubmitted (see S9).

1. What does Spring Modulith 2.2.0 offer: the completion modes and what each does to a completed row; whether the mode can differ per module or per listener; the hooks (`CompletedEventPublications`, `AbandonedEventPublications`, a custom `EventPublicationRepository`, the archive table)?
2. Two slices in one application: `billing` keeps its completed publications for a retention time, `mailing` keeps none. What is the smallest way, configured per slice?
3. With restart and resend: are unfinished publications still sent again by the resubmission path of [S9](../s9-event-resubmission/) (`FailedEventPublications`, no republish on restart)? Are kept completed rows never delivered again? Does the purge leave unfinished rows alone?
4. Data protection: what does a kept row hold, and does purging by age remove the old kept rows and nothing else?
5. How many own main-code lines does each variant need?

**Overall result: works with a workaround.** The completion mode is one setting for the whole application, so it stays `update`, and one scheduled purge, `EventPublicationsPurge` (73 lines), removes each slice's completed publications after that slice's retention from the properties. This is the recommendation; the details are in section 2, the blueprint text at the end.

## Research it comes from

The blueprint is the Fenced Slices blueprint, kept in the [fencedslices/blueprint](https://github.com/fencedslices/blueprint) repository (private for now); its rules are in [`RULES.md`](https://github.com/fencedslices/blueprint/blob/main/RULES.md). Blueprint issue: keep or delete finished events per slice, 2026-12-11. Read on 2026-12-11: the Spring Modulith reference, "Event Publication Completion" and "Managing Event Publications", <https://docs.spring.io/spring-modulith/reference/events.html> (labelled 2.2.0; the versioned URL `/reference/2.2/events.html` redirects there), and the 2.2.0 jars and their sources jars from Maven Central (`spring-modulith-events-api`, `-events-core`, `-events-jdbc`).

## Layout and versions

- One Gradle module, laid out as S9.
- The event `ordering.OrderPlaced(UUID orderId)` has two `@ApplicationModuleListener`s, `billing.BillingListener` and `mailing.MailingListener`. Both hand the call to `Deliveries`, a test stand-in that counts calls and throws when told to.
- `EventPublicationsPurge` is the purge. It runs on `events.retention.purge.cron`; `"-"`, Spring's own value for "off", switches it off.
- `RetentionApplication` carries `@EnableScheduling`. Spring Modulith Moments (its time-event feature) would switch scheduling on as well, but they are off, as in S9, so the application switches it on itself.
- `src/main/resources/application.yml` holds the settings the tests run with: `completion-mode: update`, Moments off, the schema from Flyway, the purge hourly, `billing` kept 30 days, abandoned rows kept.
- The migrations are S9's event table and the archive table, copied from `spring-modulith-events-jdbc-2.2.0.jar` (`schemas/v2/schema-postgresql-archive.sql`).
- Each test class has its own context and PostgreSQL (`postgres:18-alpine`, Testcontainers); the purge runs every second, or not at all where it would get in the way. `RestartTest` and `StartupTest` start applications themselves on one PostgreSQL. A Gradle test timeout of 10 minutes fails a hung container start.

Spring Boot 4.2.0 and Spring Modulith 2.2.0: the latest releases on Maven Central, checked on 2026-12-11 (`maven-metadata.xml`, both updated 2026-11-19), and the versions the other spikes use. Testcontainers 2.0.5 and Awaitility 4.3.0, managed by Boot; Gradle 9.9.3, the shared wrapper; JDK 25.

The build adds two artifacts to the compile classpath:
- `spring-modulith-events-core`: the public `EventPublication` has no listener id. The purge casts to `TargetEventPublication` and reads `getTargetIdentifier()`. That type belongs to Modulith's internal `events.core` package, not to its API, so it may change in an upgrade; the per-slice tests below fail if it does.
- `spring-modulith-runtime`: its `ApplicationModulesRuntime` gives the purge the application's modules.

## Results

```
$ ./gradlew --project-dir s11-keep-or-delete-per-slice clean check --rerun-tasks --no-build-cache
BUILD SUCCESSFUL in 1m 54s
```

17 tests pass (19 runs: one test runs for three keys); none is disabled.

### 1. What Spring Modulith 2.2.0 offers

**The default mode is `update`.** Read: the reference says "It defaults to `UPDATE`"; the jar's `META-INF/spring-configuration-metadata.json` gives `"defaultValue": "update"`, and `CompletionMode.from(Environment)` returns `UPDATE` when the property is not set. (S9's README calls `delete` the default; in 2.2.0 it is `update`. S9's tests set the mode, so its results do not depend on this.)

| Mode | A completed row | Backed by |
|---|---|---|
| `update` | stays in `event_publication` with `status=COMPLETED` and a `completion_date`; `CompletedEventPublications.findAll()` returns it | `UpdateModeTest.aCompletedPublicationStaysWithStatusAndCompletionDate` |
| `delete` | is deleted, for every listener; `findAll()` is empty | `DeleteModeTest.aCompletedPublicationIsDeletedForEverySlice` |
| `archive` | is copied to `event_publication_archive` with `status=COMPLETED` and a `completion_date`, then deleted from `event_publication`; `findAll()` reads the archive | `ArchiveModeTest.aCompletedPublicationMovesToTheArchiveTable` |

The mode applies to abandoned publications too (read: the reference, and `markAbandoned` in `JdbcEventPublicationRepositoryV2`); S9 tested `delete` and `update` for that.

**One mode for the whole application, not per module or listener.**
- Read: `spring-modulith-events-core-2.2.0.jar`, `META-INF/spring-configuration-metadata.json`, names one completion-mode property, `spring.modulith.events.completion-mode`, with no per-module or per-listener form. `JdbcEventPublicationAutoConfiguration` builds one `JdbcRepositorySettings` from `CompletionMode.from(environment)`, and one repository from it, which picks its SQL by that one mode. `@ApplicationModuleListener` has no attribute for it (`readOnlyTransaction`, `id`, `condition`, `propagation`). The reference documents only the global property.
- Tested: `DeleteModeTest.aCompletedPublicationIsDeletedForEverySlice`, one setting deletes both slices' rows.

**`CompletedEventPublications` and `AbandonedEventPublications` in 2.2.0** have the same three methods each (read: `javap` on `spring-modulith-events-api-2.2.0.jar`):

```java
Collection<? extends EventPublication> findAll();
void deletePublications(Predicate<EventPublication> filter);
void deletePublicationsOlderThan(Duration duration);
```

- `CompletedEventPublications.deletePublicationsOlderThan` removes completed rows whose `completion_date` is older, and nothing else: `CompletedEventPublicationsTest.deletePublicationsOlderThanRemovesOnlyOldCompletedRows` keeps a fresh completed row and an abandoned row whose completion date is just as old. It is global: no slice can be named.
- `CompletedEventPublications.deletePublications(predicate)` removes the matching completed rows: `CompletedEventPublicationsTest.deletePublicationsByPredicateRemovesOnlyMatchingCompletedRows` deletes `billing`'s completed row and leaves `mailing`'s completed row and `billing`'s abandoned row.
- `AbandonedEventPublications.deletePublicationsOlderThan` removes abandoned rows whose `completion_date` (the time they were abandoned) is older: `AbandonedRetentionTest` (see 2). Its SQL is `COMPLETION_DATE < ? AND STATUS = 'ABANDONED'` (read).
- **In `archive` mode the predicate deletes nothing.** `ArchiveModeTest.deletePublicationsByPredicateLeavesArchivedRows`: `findAll()` reads the archive table, but the delete by id runs on `event_publication` (read: `SQL_STATEMENT_DELETE` is formatted with the main table).

**A custom `EventPublicationRepository`** is possible but not small. Read only, not built: the auto-configured `jdbcEventPublicationRepository` bean has no `@ConditionalOnMissingBean`, so a replacement needs `@Primary` or a `BeanPostProcessor` that wraps it; the interface has 20 methods, 11 of them `default`, and a wrapper that misses one changes the registry's behaviour silently. A wrapper that deletes completed rows of chosen listeners would still need the age purge for the kept slice, so it adds code without removing any.

**The archive table** needs its own migration (17 lines, copied from the jar) and moves completed rows out of the main table, but it is global too, keeps rows with no end, and the predicate purge does not reach it (see above).

### 2. Two slices, one kept and one removed: works with a 73-line purge

`completion-mode=update` for the whole application, and `EventPublicationsPurge`:

```yaml
events:
  retention:
    purge:
      cron: "0 0 * * * *" # hourly; "-" switches the purge off
    slices: # per application module; a module not listed keeps nothing (retention 0)
      billing: 30d
    # abandoned: 90d # not set: abandoned publications are kept
```

For each completed publication, the purge takes the listener id (`example.retention.billing.BillingListener.on(example.retention.ordering.OrderPlaced)`), cuts it to the class, and asks `ApplicationModules.getModuleByType` for the module. It deletes the row once its completion date plus that module's retention has passed.

- **Kept and removed.** `PerSliceRetentionTest.billingKeepsItsCompletedPublicationAndMailingsIsRemoved`: `mailing`'s row is gone within a purge run; `billing`'s stays `COMPLETED`.
- **The retention boundary, from both sides.** `PerSliceRetentionTest.aKeptPublicationIsPurgedAfterItsRetentionAndNotBefore`: a `billing` row completed 31 days ago is purged; one completed 29 days ago stays `COMPLETED`, as do a fresh one and a `FAILED` row. The ages are made by moving `completion_date` back in SQL.
- **A key that names no module stops the start.** `StartupTest.aRetentionForANameThatIsNoModuleStopsTheStart`, for the keys `bill`, `biling` and `[example.retention.billing]` (a package, not a module name): each start fails with `events.retention.slices names no application module: [...]`. A typo cannot silently turn "keep 30 days" into "delete". Only module names are keys, so neither a prefix nor a package matches.
- **Keys are module names, and a nested module is its own key.** Tried on 2026-12-11 with a throw-away nested module `billing.invoices` (an `@ApplicationModule` package inside `billing`), not kept as a test: `ApplicationModules.getModuleByType` returns the nested module `billing.invoices` for its classes, not `billing`. So a listener in a nested module does not get its parent's retention; it gets 0 unless `billing.invoices` is listed itself (as `"[billing.invoices]"` in YAML, since the name has a dot). That the purge accepts such a key is read (`getModuleByName`), not tested.
- **Archive mode stops the start.** `StartupTest.archiveModeStopsTheStart`: with `completion-mode=archive` the purge refuses to start (it reads the mode with Modulith's public `CompletionMode.from(Environment)`), because its predicate cannot reach the archive table (see 1). `ArchiveModeTest` replaces the purge with a mock for that reason.
- **A listener that cannot be traced to a module is kept.** `PerSliceRetentionTest.aCompletedPublicationWhoseListenerIdNamesNoModuleIsKept`: a test listener with `@ApplicationModuleListener(id = "custom-audit")` has listener id `custom-audit`, which names no class. Its completed row stays while `mailing`'s goes. The same holds for a listener outside every module (read: `getModuleByType` is then empty).
- **Abandoned rows have their own retention, kept if none is set.** An abandoned row is a failure signal: someone has to look at it. So a slice's retention of 0 must not erase it at once. `AbandonedKeptByDefaultTest.withoutAnAbandonedRetentionAnAbandonedPublicationIsKept`, with `application.yml` as shipped (no `events.retention.abandoned`) and `abandon-after-attempts=1`: an abandoned `mailing` row moved back 365 days stays `ABANDONED` through 2 s of purges every second. `AbandonedRetentionTest.anAbandonedPublicationOutlivesItsSlicesRetentionAndGoesAfterItsOwn`, with `events.retention.abandoned=7d`: the row stays while fresh and at 6 days, although `mailing`'s retention is 0, and is removed at 8 days.

Nothing smaller was found: the mode is global (see 1), `deletePublicationsOlderThan` cannot name a slice, and the predicate is the only per-listener hook in the public API.

A `mailing` row lives until the next purge run, not until completion. A slice that must not keep its rows even that long has no per-slice option; only the global `delete` gives that.

### 3. Restart and resend

- **Unfinished rows are sent again by the S9 path.** `PerSliceRetentionTest.anUnfinishedPublicationSurvivesThePurgeAndIsResentWhileTheKeptOneIsNot`: `mailing` fails, and its row stays `FAILED` through several purge runs with retention 0. Then `applyAbandonPolicy()` and `resubmit(ResubmissionOptions.defaults())` send it again: 2 `mailing` calls, after which the purge removes the completed row.
- **Kept rows are never delivered again after a resubmit.** Same test: `billing` has 1 call, and its row stays `COMPLETED`.
- **After a restart.** `RestartTest.afterARestartOnlyTheUnfinishedPublicationIsSentAgain`: the first application completes `billing`, fails `mailing`, then stops. The second runs on the same database, with `republish-outstanding-events-on-restart` at its default `false`. It sends nothing by itself in 2 s. After a resubmit it calls `mailing` once and `billing` never, and `billing`'s kept row is still `COMPLETED`.
- **The purge leaves unfinished rows alone.** See the resend test above, and the `FAILED` row in `aKeptPublicationIsPurgedAfterItsRetentionAndNotBefore`. Read: `CompletedEventPublications.findAll()` selects `STATUS = 'COMPLETED'` (or no status with a completion date). Failed, processing, resubmitted and abandoned rows are never offered to the predicate.

### 4. Data protection: a kept row holds the id only

`UpdateModeTest.theSerializedEventHoldsOnlyTheId` asserts the kept row's event columns:

- `serialized_event` = `{"orderId":"<uuid>"}`
- `event_type` = `example.retention.ordering.OrderPlaced`
- `listener_id` = `example.retention.billing.BillingListener.on(example.retention.ordering.OrderPlaced)`

The other columns are the id, dates, a status and an attempt count. So a kept row holds what the event holds: keeping events to ids keeps personal data out of the kept rows.

Purging by age removes the old kept rows and nothing else: see the boundary test in 2.

### Scale of the purge

How it works (read in `JdbcEventPublicationRepositoryV2`): `deletePublications(predicate)` selects every completed row, filters in memory, and deletes the matches by id in batches of 100. Each row becomes a publication that holds its event as a `Supplier`; the event is deserialized only on `getEvent()`, which the purge's predicate never calls. Each row still loads its event class by name. A row whose class is gone (renamed or deleted) is logged and skipped, so the purge never deletes it.

`PurgeVolumeTest.purgeOverTenThousandKeptAndTenThousandExpiredRows` puts 10,000 kept `billing` rows and 10,000 expired `mailing` rows in the table (completed an hour ago by the database clock), runs the purge twice, and asserts that 10,000 `billing` rows and no `mailing` rows are left. Its times are printed, not asserted. Six local runs on 2026-12-11 took 217, 460, 393, 1489, 1362 and 946 ms for the first purge run, which deletes 10,000 rows. The second purge run, which only reads the 10,000 kept rows, took 54, 78, 84, 136, 220 and 165 ms.

Reasoned from these numbers, not measured beyond them: the cost grows with the kept rows, about 5 to 22 ms per thousand, and every row is held in memory during a run. Up to some hundred thousand kept rows, an hourly purge stays well under a second or a few seconds. Beyond that, replace the predicate call with one SQL `DELETE` per module: `DELETE FROM event_publication WHERE status = 'COMPLETED' AND listener_id LIKE '<module package>.%' AND completion_date < now() - <retention>`. A second `DELETE` covers modules not listed, with the reverse `NOT LIKE`. This ties the purge to the table layout, and is described here, not built. It also behaves differently from the purge in two ways. The `NOT LIKE` delete for modules not listed would also delete the rows of listeners with a custom id, which the purge keeps. And a parent module's `LIKE` prefix would match its nested modules' rows too, so they would get the parent's retention.

### 5. Own main-code lines per variant

Counted with `wc -l` over `src/main`. Not counted: the test stand-ins (`OrderPlaced`, the two listeners, `Deliveries`), the application class's other lines, and the event table migration, which every variant needs.

| Variant | Per slice? | Own lines |
|---|---|---|
| `completion-mode=delete` | no: every slice deletes | 1 (yml) |
| `completion-mode=update`, nothing else | no: every slice keeps for ever, abandoned rows too | 1 (yml) |
| `completion-mode=update` + `deletePublicationsOlderThan` in a job | no: one age for all | not built; about 25 |
| `completion-mode=archive` | no: every slice archives for ever | 1 (yml) + 17 (archive migration) |
| **`update` + `EventPublicationsPurge`** | **yes** | **85**: `EventPublicationsPurge.java` 73; `application.yml` 8 (the mode, plus `events`, `retention`, `purge`, `cron`, `slices`, one line per kept slice (here 1), and the `abandoned` comment); `@EnableScheduling` and its import in `RetentionApplication` 2; `build.gradle.kts` 2 (`spring-modulith-events-core`, `spring-modulith-runtime`) |
| custom `EventPublicationRepository` | yes | not built; more than the purge (see 1) |

## What is not proven

- **Large tables.** The limit in "Scale of the purge" is reasoned from 10,000 rows, and the SQL variant is not built.
- **Two instances.** Every instance runs the purge, and each run loads all completed rows, so the cost grows with the number of instances. Deleting the same ids twice is harmless. During a rolling deploy that changes a retention, the instances run with different settings, and the shortest retention wins. All reasoned, not tested.
- **Event classes outside the slice.** The purge matches the listener's module, not the event's, so a slice's retention follows its listeners wherever the event comes from. The test event lives in `ordering`, outside both slices, so this holds for these tests; other layouts are not tried.
- **A row whose event class is gone** is never purged (read, not tested).

## Recommendation

See the overall result at the top. The blueprint text follows.

### Text change for the blueprint

Rule 4 in `RULES.md`, which says review checks `completion-mode=update`, becomes:

> 4. The event publication registry runs with `spring.modulith.events.completion-mode=update`, for the whole application; the mode cannot be set per slice, and `archive` is not allowed (the purge refuses to start with it). Completed publications are removed by the one scheduled purge in `app`: it keeps each slice's completed publications for the retention set in `app`'s `application.yml` under `events.retention.slices.<module name>` (one line per module that keeps; a nested module is its own key and does not inherit its parent's), removes the rest at the next run, refuses to start on a key that names no module, and keeps abandoned publications until `events.retention.abandoned`, if set. Review checks the mode and the retention lines, and that `EventPublicationRetentionRulesTest` in `app` passes. That test fails when any slice package depends on `CompletedEventPublications`, `AbandonedEventPublications` or `EventPublicationRepository`, and when any `@ApplicationModuleListener` sets a non-empty `id`, so each publication can be traced to its slice. Events carry ids, not personal data.

The blueprint's `README.md`, which still says `delete`, becomes, in its plan:

> Completed event publications are kept, with `completion-mode=update`, and purged per slice: a scheduled job in `app` calls `CompletedEventPublications.deletePublications(...)` and keeps a slice's completed publications for that slice's `events.retention.slices` time, 0 unless the slice sets one; it refuses to start on a name that is no module, and keeps rows it cannot trace to a module. Abandoned publications are kept until `events.retention.abandoned`, if set, and archive mode is refused. Failed publications are never purged (spike s11-keep-or-delete-per-slice).
