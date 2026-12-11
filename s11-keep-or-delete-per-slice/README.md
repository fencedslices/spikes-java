# s11: Keep or delete finished event publications, per slice

Run on 2026-12-11, macOS, JDK 25.0.2, Docker 29.5.2, and in CI (ubuntu-latest, JDK 25).

## Question

Can each slice choose by configuration whether its finished (completed) event publications are deleted, or kept for a retention time (for audit), with Spring Modulith's own features and the least own code? Events carry minimal data.

1. What does Spring Modulith 2.2.0 offer: the completion modes and what each does to a completed row; whether the mode can differ per module or per listener; the hooks (`CompletedEventPublications`, a custom `EventPublicationRepository`, the archive table)?
2. Two slices in one application: `billing` keeps its completed publications for a retention time, `mailing` keeps none. What is the smallest way, configured per slice?
3. With restart and resend: are unfinished publications still sent again by the resubmission path of S9 (`FailedEventPublications`, no republish on restart)? Are kept completed rows never delivered again? Does the purge leave unfinished rows alone?
4. Data protection: what does a kept row hold, and does purging by age remove the old kept rows and nothing else?
5. How many own main-code lines does each variant need?

**Overall result: works with a workaround.** The completion mode is one setting for the whole application. Per-slice retention needs one small scheduled purge (50 lines) on top of `completion-mode=update`, calling `CompletedEventPublications.deletePublications(predicate)` with a retention per slice package from the properties; a retention of 0 deletes.

## Research it comes from

Blueprint issue: keep or delete finished events per slice, 2026-12-11. Read on 2026-12-11: the Spring Modulith reference, "Event Publication Completion" and "Managing Event Publications", <https://docs.spring.io/spring-modulith/reference/events.html> (labelled 2.2.0; the versioned URL `/reference/2.2/events.html` redirects there), and the 2.2.0 jars and their sources jars from Maven Central (`spring-modulith-events-api`, `-events-core`, `-events-jdbc`).

## Layout and versions

One Gradle module, laid out as S9. The event `ordering.OrderPlaced(UUID orderId)` has two `@ApplicationModuleListener`s, one in each slice package: `billing.BillingListener` and `mailing.MailingListener`. Both hand the call to `Deliveries`, a test stand-in that counts calls and throws when told to. `CompletedPublicationsPurge` is the per-slice purge; it carries `@EnableScheduling`, since Moments are off as in S9. `src/main/resources/application.yml` holds the settings the tests run with: `completion-mode: update`, Moments off, the schema from Flyway, the purge every hour, and `billing` kept 30 days. The migrations are S9's event table and the archive table, copied from `spring-modulith-events-jdbc-2.2.0.jar` (`schemas/v2/schema-postgresql-archive.sql`). Each test class has its own context and PostgreSQL (`postgres:18-alpine`, Testcontainers); the tests set the purge interval to 500 ms and switch the purge off where it would get in the way. `RestartTest` starts two applications one after the other on one PostgreSQL.

Spring Boot 4.2.0 and Spring Modulith 2.2.0: the latest releases on Maven Central, checked on 2026-12-11 (`maven-metadata.xml`, both updated 2026-11-19), and the versions the other spikes use. Testcontainers 2.0.5 and Awaitility 4.3.0, managed by Boot; Gradle 9.9.3, the shared wrapper; JDK 25.

The build adds `spring-modulith-events-core` to the compile classpath (one line): the public `EventPublication` has no listener id; `TargetEventPublication.getTargetIdentifier()`, in the core artifact, has it. The starter brings that artifact only at run time.

## Results

```
$ ./gradlew --project-dir s11-keep-or-delete-per-slice clean check
BUILD SUCCESSFUL in 1m 21s
```

14 tests pass; none is disabled. In CI the same build took 38 s.

### 1. What Spring Modulith 2.2.0 offers

**The default mode is `update`.** Read: the reference says "It defaults to `UPDATE`"; the jar's `META-INF/spring-configuration-metadata.json` gives `"defaultValue": "update"`, and `CompletionMode.from(Environment)` returns `UPDATE` when the property is not set. (S9's README calls `delete` the default; in 2.2.0 it is `update`. S9's tests set the mode, so its results do not depend on this.)

| Mode | A completed row | Backed by |
|---|---|---|
| `update` | stays in `event_publication` with `status=COMPLETED` and a `completion_date`; `CompletedEventPublications.findAll()` returns it | `UpdateModeTest.aCompletedPublicationStaysWithStatusAndCompletionDate` |
| `delete` | is deleted, for every listener; `findAll()` is empty | `DeleteModeTest.aCompletedPublicationIsDeletedForEverySlice` |
| `archive` | is copied to `event_publication_archive` with `status=COMPLETED` and a `completion_date`, then deleted from `event_publication`; `findAll()` reads the archive | `ArchiveModeTest.aCompletedPublicationMovesToTheArchiveTable` |

The mode applies to abandoned publications too (read: the reference, and `markAbandoned` in `JdbcEventPublicationRepositoryV2`); S9 tested `delete` and `update` for that.

**One mode for the whole application, not per module or listener.**
- `DeleteModeTest.theCompletionModeIsOnePropertyForTheWholeApplication`: every `spring-configuration-metadata.json` on the classpath together names one property with `completion-mode` in it, `spring.modulith.events.completion-mode`.
- `DeleteModeTest.aCompletedPublicationIsDeletedForEverySlice`: one setting deletes both slices' rows.
- Read in the jar: `JdbcEventPublicationAutoConfiguration` builds one `JdbcRepositorySettings` from `CompletionMode.from(environment)` and one repository from it; the repository picks the SQL by that one mode, never by listener. `@ApplicationModuleListener` has no attribute for it (`readOnlyTransaction`, `id`, `condition`, `propagation`). The reference documents only the global property.

**`CompletedEventPublications` in 2.2.0** has exactly three methods (read: `javap` on `spring-modulith-events-api-2.2.0.jar`):

```java
Collection<? extends EventPublication> findAll();
void deletePublications(Predicate<EventPublication> filter);
void deletePublicationsOlderThan(Duration duration);
```

- `deletePublicationsOlderThan` removes completed rows whose `completion_date` is older, and nothing else: `CompletedEventPublicationsTest.deletePublicationsOlderThanRemovesOnlyOldCompletedRows` keeps a fresh completed row and an abandoned row whose completion date is just as old. The SQL is `COMPLETION_DATE < ? AND (STATUS = 'COMPLETED' OR STATUS IS NULL)` (read). It is global: no slice can be named.
- `deletePublications(predicate)` removes the matching completed rows: `CompletedEventPublicationsTest.deletePublicationsByPredicateRemovesOnlyMatchingCompletedRows` deletes `billing`'s completed row and leaves `mailing`'s completed row and `billing`'s abandoned row. Read in the jar: it loads every completed publication (`findAll()`, deserializing each event), filters in memory, then deletes by id in batches of 100.
- **In `archive` mode the predicate deletes nothing.** `ArchiveModeTest.deletePublicationsByPredicateLeavesArchivedRows`: `findAll()` reads the archive table, but the delete by id runs on `event_publication` (read: `SQL_STATEMENT_DELETE` is formatted with the main table). `deletePublicationsOlderThan` does work on the archive: `ArchiveModeTest.deletePublicationsOlderThanPurgesOldArchivedRows`.

**A custom `EventPublicationRepository`** is possible but not small. Read only, not built: the auto-configured `jdbcEventPublicationRepository` bean has no `@ConditionalOnMissingBean`, so a replacement needs `@Primary` or a `BeanPostProcessor` that wraps it; the interface has 20 methods, 11 of them `default`, and a wrapper that misses one changes the registry's behaviour silently. A wrapper that deletes completed rows of chosen listeners would still need the age purge for the kept slice, so it adds code without removing any.

**The archive table** needs its own migration (17 lines, copied from the jar) and moves completed rows out of the hot table, but it is global too, keeps rows with no end, and the predicate purge does not reach it (see above).

### 2. Two slices, one kept and one removed: works with a 50-line purge

`completion-mode=update` for the whole application, and `CompletedPublicationsPurge`, a `@Scheduled` job that calls

```java
completed.deletePublications(publication -> publication.getCompletionDate()
        .map(completedAt -> !completedAt.plus(retentionOf(publication)).isAfter(now))
        .orElse(false));
```

`retentionOf` takes the listener id (`example.retention.billing.BillingListener.on(example.retention.ordering.OrderPlaced)`), finds the configured slice package it starts with, and returns that retention; a slice not listed gets 0, so its completed rows go at the next run. The configuration per slice:

```yaml
events:
  retention:
    purge:
      interval: 1h
    slices:
      "[example.retention.billing]": 30d
```

- `PerSliceRetentionTest.billingKeepsItsCompletedPublicationAndMailingsIsRemoved`: `mailing`'s row is gone within one purge run; `billing`'s stays `COMPLETED`.
- `PerSliceRetentionTest.aKeptPublicationOlderThanItsRetentionIsPurgedAndNothingElse`: see 4.

Nothing smaller was found: the mode is global (see 1), `deletePublicationsOlderThan` cannot name a slice, and the predicate is the only per-listener hook in the public API.

A `mailing` row lives until the next purge run, not until completion. A slice that must not keep its rows even that long has no per-slice option; only the global `delete` gives that.

### 3. Restart and resend

- **Unfinished rows are sent again by the S9 path.** `PerSliceRetentionTest.anUnfinishedPublicationSurvivesThePurgeAndIsResentWhileTheKeptOneIsNot`: `mailing` fails, its row stays `FAILED` through several purge runs with retention 0; then `applyAbandonPolicy()` and `resubmit(ResubmissionOptions.defaults())` send it again: 2 `mailing` calls, after which the purge removes the completed row.
- **Kept rows are never delivered again after a resubmit.** Same test: `billing` has 1 call and its row stays `COMPLETED`. `UpdateModeTest.aCompletedPublicationIsNotDeliveredAgainByResubmit`: no second call in 2 s after a resubmit.
- **After a restart.** `RestartTest.afterARestartOnlyTheUnfinishedPublicationIsSentAgain`: the first application completes `billing` and fails `mailing`, then stops. The second, on the same database and with `republish-outstanding-events-on-restart` at its default `false`, sends nothing by itself in 2 s; after a resubmit it calls `mailing` once and `billing` never, and `billing`'s kept row is still `COMPLETED`.
- **The purge leaves unfinished rows alone.** The resend test above, and the `FAILED` row in `aKeptPublicationOlderThanItsRetentionIsPurgedAndNothingElse`. Read: `findAll()` selects `STATUS = 'COMPLETED'` (or no status with a completion date), so failed, processing, resubmitted and abandoned rows are never offered to the predicate.

### 4. Data protection: a kept row holds the id only

`UpdateModeTest.theSerializedEventHoldsOnlyTheId` asserts the whole kept row's event columns:

- `serialized_event` = `{"orderId":"<uuid>"}`
- `event_type` = `example.retention.ordering.OrderPlaced`
- `listener_id` = `example.retention.billing.BillingListener.on(example.retention.ordering.OrderPlaced)`

A whole kept row, printed by the test: `{id=b0c55dde-..., listener_id=example.retention.billing.BillingListener.on(example.retention.ordering.OrderPlaced), event_type=example.retention.ordering.OrderPlaced, serialized_event={"orderId":"c0083387-..."}, publication_date=2026-12-11 02:03:17.246346, completion_date=2026-12-11 02:03:17.26308, status=COMPLETED, completion_attempts=1, last_resubmission_date=2026-12-11 02:03:17.246346}`.

So a kept row holds what the event holds: keeping events to ids keeps personal data out of the kept rows. The other columns are dates, a status and an attempt count.

`PerSliceRetentionTest.aKeptPublicationOlderThanItsRetentionIsPurgedAndNothingElse`: a kept `billing` row whose completion date is set back 31 days (retention 30 days) is removed by the purge; a fresh `billing` row and a `FAILED` `mailing` row stay. The age is made by moving `completion_date` back in SQL; waiting 30 days is not practical.

### 5. Own main-code lines per variant

`wc -l` over `src/main`, without the test stand-ins (`RetentionApplication`, `OrderPlaced`, the two listeners, `Deliveries`) and without the event table migration, which every variant needs.

| Variant | Per slice? | Own lines |
|---|---|---|
| `completion-mode=delete` | no: every slice deletes | 1 (yml) |
| `completion-mode=update`, nothing else | no: every slice keeps for ever | 1 (yml) |
| `completion-mode=update` + `deletePublicationsOlderThan` in a job | no: one age for all | not built; about 25 |
| `completion-mode=archive` | no: every slice archives for ever | 1 (yml) + 17 (archive migration) |
| **`update` + `CompletedPublicationsPurge`** | **yes** | **50 (Java) + 7 (yml: the mode, then `events`, `retention`, `purge`, `interval`, `slices` and one line per kept slice) + 1 (build: `spring-modulith-events-core`) = 58** |
| custom `EventPublicationRepository` | yes | not built; more than the purge, since the kept slice still needs a purge (see 1) |

## What is not proven

- **Scale.** `deletePublications(predicate)` loads and deserializes every completed row on each run (read). With long retentions and many events that grows; a plain SQL `DELETE ... WHERE status = 'COMPLETED' AND listener_id LIKE ? AND completion_date < ?` per slice would not, at the cost of depending on the table layout. Neither the cost nor the SQL variant is measured or built.
- **Two instances.** Both run the purge; deleting the same ids twice is harmless (reasoned, not tested).
- **Event classes whose package is not under the slice.** The purge matches the listener's package, not the event's, so a slice's retention follows its listeners wherever the event comes from (reasoned; the test event lives in `ordering`, outside both slices).
- **A listener id set with `@ApplicationModuleListener(id = ...)`** does not start with the package, so the purge would treat it as an unlisted slice (retention 0). Read, not tested.

## Recommendation

Keep `spring.modulith.events.completion-mode=update` for the whole application, and add one scheduled purge in `app` that calls `CompletedEventPublications.deletePublications(predicate)` with a retention per slice package from `events.retention.slices`, 0 by default. A slice opts into keeping by adding its line; slices that add nothing have their completed rows removed at the next run. Do not use `archive` with this purge: the predicate does not reach the archive table. Events carry ids only, so kept rows carry no personal data.

### Text change for the blueprint

Rule 4 in `RULES.md`, which says review checks `completion-mode=update`, becomes:

> 4. The event publication registry runs with `spring.modulith.events.completion-mode=update`, for the whole application; the mode cannot be set per slice. Completed publications are removed by the one scheduled purge in `app`, which keeps each slice's completed publications for the retention set in `events.retention.slices.[<slice package>]` and removes the rest; a slice not listed keeps none. Review checks the mode, that no slice purges or deletes publications itself, and that events carry ids, not personal data.

The blueprint's `README.md`, which still says `delete`, becomes, in its plan:

> Completed event publications are kept, with `completion-mode=update`, and purged per slice: a scheduled job in `app` calls `CompletedEventPublications.deletePublications(...)` and keeps a slice's completed publications for that slice's `events.retention.slices` time, 0 unless the slice sets one (spike s11-keep-or-delete-per-slice). Failed and abandoned publications are never purged by it.
