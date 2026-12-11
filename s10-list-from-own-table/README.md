# s10: A list from the slice's own table, without a position counter

Run on 2026-12-11, macOS, JDK 25.0.2, Docker 29.5.2.

## Question

A *slice* is a part of the application with its own code and its own tables; here each slice is a Spring Modulith application module. Can a slice serve an always-correct list from its own table with Spring Data JDBC and Spring Modulith only, without its own event-position machinery? Such machinery means:

- a gapless position counter table;
- an applied-positions table;
- a *watermark*: a stored "everything up to position N is applied" marker;
- a *position header*: an HTTP response header that carries the write's position, which the browser sends back until the reader reports that position applied.

The aim is the least own code that cannot be taken from Spring itself.

Modulith terms used below: a *publication* is the registry's row for one event and one listener; it is *completed* when the listener has finished; a failed one can be *resubmitted* (sent to the listener again) by `FailedEventPublications.resubmit(...)`, whose `min-age` keeps publications younger than that out; after a set number of attempts a publication is *abandoned* and no longer sent.

1. Read-your-own-write: a request writes through Spring Data JDBC, and the list reads the same table in the same slice. Is it correct right after the write?
2. A second slice keeps a copy from an event (`@ApplicationModuleListener`, the JDBC event publication registry). What does the user see right after the write? How far can the copy lag? What does a screen that must wait for the copy need? Is any counter or watermark still needed, and when?
3. Restart and resend of an unfinished event: is the copy safe from repeated delivery when it is written by key?
4. How many own main-code lines does each variant take?

**Overall result: works.** What to use, and when a position is still needed: see [Recommendation](#recommendation).

## Research it comes from

No research note to link. The question was set on 2026-12-11; the Spring Modulith 2.2.0 and Spring Data JDBC 4.2.0 jars were read the same day. [`s9-event-resubmission`](../s9-event-resubmission/) (section 6) showed that Modulith 2.2 can deliver one publication twice; this spike reuses its way of making that happen and proves that the copy stays correct under it.

## Layout and versions

One Gradle module, two slices. `SlicesTest.theSlicesHaveNoCyclesAndNoAccessToEachOthersInternals` runs `ApplicationModules.verify()`, which checks for dependency cycles between slices and for access to another slice's internal packages.

- `notes`: `Note` (a record with a database-made id and Spring Data's `@Version`), `NoteRepository` (`ListCrudRepository`), `Notes` (add, edit, list; publishes `NoteSaved` in the same transaction). Table `note`.
- `board`: `NoteCopier` (`@ApplicationModuleListener(id = "board.note-copier")` for `NoteSaved`), `NoteCopyRepository` (one `@Query` upsert: `INSERT ... ON CONFLICT (id) DO UPDATE ... WHERE note_copy.version < EXCLUDED.version`), `Board` (list, `has(id, version)`, `caughtUpTo(time)`). Table `note_copy`.

A production application also needs a job that resends failed publications: [S9's `ResubmitJob`](../s9-event-resubmission/src/main/java/example/resubmission/ResubmitJob.java), 31 lines. It is not copied here: the tests call `FailedEventPublications.resubmit(...)` themselves, at the moment they choose. In production a failed copy waits for that job: about its `min-age` plus one job interval (S9 proposes 1 minute each; S9's settings, not measured here); an abandoned copy never arrives (S9, section 3).

A "request" is one call of a `@Transactional` service method; HTTP adds nothing to the order of commit and read (reasoning). A "screen" is the test code that calls the services and polls.

Versions: Spring Boot 4.2.0 and Spring Modulith 2.2.0, the latest releases on Maven Central, checked 2026-12-11 (`maven-metadata.xml`: `release` 4.2.0 and 2.2.0, both from 2026-11-19), and the versions the other spikes use. Spring Data JDBC 4.2.0, Flyway 12.11.0, PostgreSQL driver 42.7.14, Testcontainers 2.0.5 and Awaitility 4.3.0, all managed by Boot; `postgres:18-alpine`; Gradle 9.9.3, the shared wrapper, with the Spring Boot Gradle plugin, which sets the compiler flag `-parameters` that the upsert's named parameters need (as in [`s6-cucumber-journey`](../s6-cucumber-journey/)).

Test settings:

- `spring.modulith.events.completion-mode=update`, set explicitly although it is the 2.2.0 default (configuration metadata in `spring-modulith-events-core-2.2.0.jar`): completed publications stay, so the tests can read their status.
- `spring.modulith.events.jdbc.schema-initialization.enabled=false`, since the table comes from Flyway. The metadata says its default is `false`, but the code turns it on when it is unset ([`s2-modulith-flyway`](../s2-modulith-flyway/), section 4).
- Modulith Moments (`spring-modulith-moments`, which publishes time-passing events and switches scheduling on) off.
- `FailingListener`, a test-only second listener of `NoteSaved`, which fails for one marker text.

Two things found by failing builds on 2026-12-11: `spring-modulith-events-core` on the compile classpath, for `EventPublicationRegistry`, which the starter puts on the runtime classpath only; and times cut to microseconds (`Note.now()`), because on Linux `Instant.now()` has nanoseconds, PostgreSQL keeps microseconds, and the note a write returned did not equal the note the list read back (seen in CI, not on macOS).

## Results

```
$ ./gradlew --project-dir s10-list-from-own-table clean check --rerun-tasks --no-build-cache
BUILD SUCCESSFUL in 18s
```

11 tests pass; none is disabled.

### 1. Read-your-own-write: works, with no position code

`OwnTableTest.theListShowsEveryWriteRightAfterIt`, a smoke check: 100 times, add a note and read the list, then edit it and read the list. Every read shows the write it follows. The write commits before the method returns, and the next read sees the commit; the slice has no position code.

### 2. A copy kept from an event

**What the user sees right after the write.** The own list has the write; the copy may not. `CopyTest.rightAfterTheWriteTheOwnListHasItAndTheCopyMayNot` holds back the copy (a table lock on `note_copy`), writes, and finds the note in the own list and not in the copy for a full second, with `caughtUpTo(written)` false, `written` being a time the screen takes with `Instant.now()` after the write returned, and `caughtUpTo` of the held publication's own `publication_date` false too (the bound is inclusive); after the lock ends, `caughtUpTo` turns true and the copy has the note. Without a hold, the copy was missing right after the write in almost every case (printed, not asserted: 198 to 200 of 200 sequential writes, over twelve runs on 2026-12-11).

**How far the copy lags.** `CopyTest.aScreenThatAsksForItsKeyUntilItIsThereSeesEveryWrite` asserts only that every copy arrives within 5 s. Printed for 200 writes, one at a time, on 2026-12-11: median 2.8 to 13.5 ms, p99 5.8 to 203 ms, max 14 to 527 ms over eleven runs. That is the normal case; a failed copy waits for the [resend job](#layout-and-versions).

**A screen that waits for its own write needs the key and the version.** `Notes.add` and `Notes.edit` return the note, so the screen asks `Board.has(id, version)` until it is true: 4 lines over a Spring Data derived query, `existsByIdAndVersionGreaterThanEqual`. The key alone is not enough for an edit, since the key is already in the copy. `CopyTest.aScreenThatWaitsForAnEditAsksForTheKeyAndTheVersion` edits while the copy is held: `has(id, 0)` is true and `has(id, 1)` is false for a full second; after the hold ends, `has(id, 1)` turns true and `board.list()` shows the new text at version 1. `aScreenThatAsksForItsKeyUntilItIsThereSeesEveryWrite` waits so for each of its 200 adds.

**"Everything up to my last write" needs more than the last key.** Copies are made one event at a time, on separate threads, so the last key in the copy says nothing about earlier ones. `CopyTest.theLastKeyCopiedDoesNotMeanTheEarlierOnesAreAndThePublicationTableTellsWhen`: a check constraint makes the first of five copies fail; the last note is in the copy and the first is not. `Board.caughtUpTo(afterLast)`, with a time taken after the last write returned, is false while the first publication is failed, and `caughtUpTo(beforeFirst)` is true. After the constraint goes and Modulith resends the event, `caughtUpTo(afterLast)` turns true, and at that moment the first note is in the copy.

`caughtUpTo(T)` asks `EventPublicationRegistry.findIncompletePublications()` whether any publication for the board's listener was published at or before `T` (`EventPublication.getPublicationDate()`). No own table, counter, watermark or time column.

- **The bound and its basis**, read in `spring-modulith-events-core-2.2.0.jar`: `DefaultEventPublicationRegistry.store` stamps each publication with `clock.instant()` inside the write's transaction; the row becomes visible when that transaction commits; the caller takes `T` with `Instant.now()` after the write returns, on the thread that wrote. Without a `Clock` bean, Modulith uses `Clock.systemUTC()` (`EventPublicationAutoConfiguration` takes an `ObjectProvider<Clock>`), the same source as `Instant.now()`. An application that declares its own `Clock` bean must take the caller's time from that bean, because Modulith uses it. PostgreSQL stores the date rounded to microseconds; the bound is inclusive, and `rightAfterTheWrite...` checks it at the stored date itself.
- **Why not `findIncompletePublicationsPublishedBefore(Instant)`.** `EventPublicationRepository` has it in 2.2.0, but it filters strictly before, so it would miss a publication stamped exactly at `T`; `caughtUpTo` filters itself, inclusively.
- **The listener-id filter** (`board.note-copier`) keeps another listener of the same event from holding the board back: `CopyTest.anotherListenersFailedPublicationDoesNotHoldTheBoardBack` leaves `FailingListener`'s publication `FAILED` and finds `caughtUpTo` true; without the filter that test fails.

A completed publication means a committed copy, because with `spring.modulith.events.completion=in-listener`, the default, the completion is written in the listener's own transaction (read in the jar, as S9 section 6).

**`caughtUpTo` covers only the caller's own writes, already committed.** Its limits, in one list:

- **A write not yet committed is invisible.** A note that another request saved earlier but has not committed has no publication yet. `CopyTest.caughtUpToDoesNotWaitForAnEarlierNoteThatIsNotCommittedYet`: one transaction holds an earlier note open, `caughtUpTo` for a time after a later own write is true, and the held note's copy is missing. The caller's own writes are committed when its requests return, so they are covered.
- **The clock** (reasoning). A wall clock that steps backward between the write and the time taken after it is the unsafe direction: `T` can then fall before the publication date, and `caughtUpTo` says true too early. Across instances, clock skew is the same gap: a write stamped on an instance with a clock ahead may be skipped. A user whose requests all go to one instance avoids skew, not a backward step. A small margin, `caughtUpTo(T.plus(margin))`, only waits longer; it is not built in, because `caughtUpTo(beforeFirst)` in the test above would then wait for the first note too.
- **An abandoned copy is hidden.** An abandoned publication is not incomplete, so `caughtUpTo` says true while that copy is missing (read in `spring-modulith-events-jdbc-2.2.0.jar`, `JdbcEventPublicationRepositoryV2`: `COMPLETION_DATE IS NULL OR STATUS NOT IN ('COMPLETED', 'ABANDONED')`). Abandoned copies need their own alert, from `AbandonedEventPublications` / `FailedEventPublications` or from monitoring of the publication table.
- **A failed copy keeps it false** until the [resend job](#layout-and-versions) runs; a screen needs its own time limit.
- **Cost.** It loads every open publication on each call (same query). That is fine only while the backlog of open publications is small and screens poll at a sensible interval, for example a few times a second at most.
- **Not public API.** `EventPublicationRegistry` is in `org.springframework.modulith.events.core`, not in the events API; the starter has it at runtime only (observed in the build).

**Is a counter still needed? Yes, in two cases.**

- **(a) An incremental reader.** A reader that fetches only rows newer than the newest it has seen, by time or by a sequence number, misses a row saved earlier but committed later. `OwnTableTest.aReaderThatKeepsTheNewestTimeItSawMissesALateCommit`: a slow request saves "early", a second request saves and commits "late", the reader sees only "late" and keeps its time; then "early" commits with an earlier time, and the reader's next "newer than" read never shows it. The full list has both. Creation order is not commit order, on the own table and on the copy alike.
- **(b) A global "caught up as of T".** A reader that must know that everything committed by anyone up to a point is reflected cannot use `caughtUpTo`, because of the first limit above (a write not yet committed is invisible).

Reasoning, not tested: a database sequence has the same gap, since it is taken at insert, not at commit. A position handed out in commit order closes it, for example a counter row that writers update one at a time. A PostgreSQL alternative without serializing writers: store `pg_current_xact_id()` with each row, and let a reader read only up to `pg_snapshot_xmin(pg_current_snapshot())`, below which no transaction is still open.

### 3. Restart and repeated delivery: the copy stays correct

- **An unfinished event sent twice at once after a restart.** `RedeliveryTest.anUnfinishedEventSentTwiceAtOnceAfterARestartLeavesOneCopy`: in a first application the copy fails (a check constraint) and the application stops with the publication `FAILED`. A second application on the same database lifts the constraint, holds the copy table, and resends the publication twice, the way S9 does: one `resubmit` reads the list of failed publications and waits in its filter before it claims the entry; a second `resubmit` claims and starts it; then the first claims it too, because the claim also succeeds on a publication already in progress. PostgreSQL shows two copy inserts waiting at once (`pg_stat_activity`). Released, both finish: one copy row with the right text, the publication `COMPLETED` with `completion_attempts=3` (printed). Beyond S9, this pins that the second delivery does not fail on the duplicate key and that the publication completes.
- **An older version sent again after a newer one.** `RedeliveryTest.anOlderVersionSentAgainAfterANewerOneLeavesTheNewerCopy`: the copy of version 0 fails, the edit's version 1 is copied, then version 0 is resent and handled. The copy keeps version 1, because the upsert changes a row only for a higher version. Without the `WHERE note_copy.version < EXCLUDED.version` guard this test fails, with the old text at version 0 in the copy.

Rows that change need the per-row version as a guard, and Spring Data's `@Version` already counts it. Spring Data JDBC 4.2's own `JdbcAggregateOperations.upsert(T)` cannot carry that guard: its PostgreSQL form is `INSERT INTO %s (%s) VALUES (%s) ON CONFLICT (%s) DO UPDATE SET %s`, with no `WHERE` (read in `spring-data-relational-4.2.0.jar`, `UpsertStatementRenderers$Postgres`). For rows that are only ever added, it or a plain upsert by key is enough (read and reasoned, not tested).

### 4. Own main-code lines

`wc -l` over `src/main`, on 2026-12-11. There are no test-only stand-ins in `src/main`. `V1__event_publication.sql` (18 lines) is Modulith's documented schema, copied, and counted in no variant.

| Variant | Files (lines) | Own lines |
|---|---|---|
| A. List from the own table, read-your-own-write | `ListApplication` 12, `Note` 20, `NoteRepository` 10, `Notes` 32 (without its 8 event lines), `V2__note.sql` 8 | **82** |
| B. Copy from the event, written by key and version; a screen waits for its key and version | `NoteSaved` 8, the event lines of `Notes` 8, `NoteCopy` 9, `NoteCopyRepository` 23 (the derived query, 2 of them), `NoteCopier` 20, `Board` 25 (`has(id, version)`, 5 of them), `V3__note_copy.sql` 8; plus the [resend job](#layout-and-versions), 31, not in this build | **101** (+31) |
| C. A screen waits for "all my writes up to my last one" | `Board.caughtUpTo` with its imports and field, 15; the listener id constant in `NoteCopier`, 2; one build line | **18** |

## Recommendation

- **The slice's own list: read the own table.** Spring Data JDBC and a transactional write are enough; no position code.
- **A copy in another slice:** an `@ApplicationModuleListener` that upserts by key with the source row's `@Version` as guard, plus the resend job. A screen that waits for its own write polls the copy by the key and version the write returned (`has(id, version)`); the key and version are ordinary data in the response. A screen that waits for all of the caller's own writes up to the last one asks `caughtUpTo` (18 lines), within the limits in 2, with an alert for abandoned copies; from a browser it needs a header (see [What is not proven](#what-is-not-proven)).
- **Heavier position machinery is justified exactly when** (a) a reader reads incrementally, "only rows newer than I saw", and must not miss a row (a change feed, a push stream that resumes, a cache that applies only new rows), or (b) a reader must know that everything committed by anyone up to a point is reflected (a global "caught up as of T"); and re-reading the whole list or a known set of keys is not an option. No own position machinery was built here, because no other case needed it. Reasoned, not tested: the same holds when the copy lives where the publication registry cannot be read (another database or process).

## What is not proven

- HTTP and a browser: the screen is test code calling services (reasoning: HTTP adds no ordering). A browser cannot use the server's clock, so for `caughtUpTo` the server must return `T` with the write and the screen must send it back: a time-valued position header. `has(id, version)` needs no header, since the key and version are ordinary response data (reasoning, not built).
- `caughtUpTo` across instances with skewed clocks, with abandoned publications, and under a large backlog: reasoned or read, not tested.
- Deletes. A version-guarded upsert cannot remove a copy, and a late delivery of an older event would bring a deleted row back; a delete needs a tombstone row with a version (reasoned, not built).
- The commit-ordered position and the `pg_current_xact_id()` alternative: reasoned, not built.
- A reader that reads "newer than the newest seen, minus a margin", and drops what it already has by key, may avoid a counter if transactions have a bounded length: reasoned, not tested.
