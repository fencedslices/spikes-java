# s10: A list from the slice's own table, without a position counter

Run on 2026-12-11, macOS, JDK 25.0.2, Docker 29.5.2.

## Question

A *slice* is a part of the application with its own code and its own tables; here each slice is a Spring Modulith application module. Can a slice serve an always-correct list from its own table with Spring Data JDBC and Spring Modulith only, without its own event-position machinery? Such machinery means: a gapless position counter table; an applied-positions table; a *watermark*, a stored "everything up to position N is applied" marker; and a *position header*, an HTTP response header that carries the write's position, which the browser sends back until the reader reports that position applied. The aim is the least own code that cannot be taken from Spring itself.

1. Read-your-own-write: a request writes through Spring Data JDBC, and the list reads the same table in the same slice. Is it correct right after the write?
2. A second slice keeps a copy from an event (`@ApplicationModuleListener`, the JDBC event publication registry). What does the user see right after the write? How far can the copy lag? What does a screen that must wait for the copy need? Is any counter or watermark still needed, and when?
3. Restart and resend of an unfinished event: is the copy safe from repeated delivery when it is written by key?
4. How many own main-code lines does each variant take?

**Overall result: works for the own list and for a copy that the caller waits on for its own writes; a position is still needed for incremental readers and for a global "caught up as of T".**

## Research it comes from

No research note to link. The question was set on 2026-12-11; the Spring Modulith 2.2.0 and Spring Data JDBC 4.2.0 jars were read the same day. [`s9-event-resubmission`](../s9-event-resubmission/) (section 6) showed that Modulith 2.2 can deliver one publication twice; this spike reuses its way of making that happen and proves that the copy stays correct under it.

## Layout and versions

One Gradle module, two slices. `SlicesTest.theSlicesHaveNoCyclesAndNoAccessToEachOthersInternals` runs `ApplicationModules.verify()`, which checks for dependency cycles between slices and for access to another slice's internal packages.

- `notes`: `Note` (a record with a database-made id and Spring Data's `@Version`), `NoteRepository` (`ListCrudRepository`), `Notes` (add, edit, list; publishes `NoteSaved` in the same transaction). Table `note`.
- `board`: `NoteCopier` (`@ApplicationModuleListener(id = "board.note-copier")` for `NoteSaved`), `NoteCopyRepository` (one `@Query` upsert: `INSERT ... ON CONFLICT (id) DO UPDATE ... WHERE note_copy.version < EXCLUDED.version`), `Board` (list, `has(id)`, `caughtUpTo(savedAt)`). Table `note_copy`.

A production application also needs a job that resends failed publications: [S9's `ResubmitJob`](../s9-event-resubmission/src/main/java/example/resubmission/ResubmitJob.java), 31 lines. It is not copied here: the tests call `FailedEventPublications.resubmit(...)` themselves, at the moment they choose.

A "request" is one call of a `@Transactional` service method; HTTP adds nothing to the order of commit and read (reasoning). A "screen" is the test code that calls the services and polls.

Spring Boot 4.2.0 and Spring Modulith 2.2.0: the latest releases on Maven Central, checked 2026-12-11 (`maven-metadata.xml`: `release` 4.2.0 and 2.2.0, both from 2026-11-19), and the versions the other spikes use. Spring Data JDBC 4.2.0, Flyway 12.11.0, PostgreSQL driver 42.7.14, Testcontainers 2.0.5 and Awaitility 4.3.0, all managed by Boot; `postgres:18-alpine`; Gradle 9.9.3, the shared wrapper. Test settings: `spring.modulith.events.completion-mode=update`, so completed publications stay and the tests can read their status; Modulith Moments (`spring-modulith-moments`, which publishes time-passing events and switches scheduling on) off.

Three things found by failing builds on 2026-12-11: the compiler flag `-parameters`, or the upsert's named parameters do not bind (as in [`s6-cucumber-journey`](../s6-cucumber-journey/)); `spring-modulith-events-core` on the compile classpath, for `EventPublicationRegistry`, which the starter puts on the runtime classpath only; and times cut to microseconds (`Note.now()`), because on Linux `Instant.now()` has nanoseconds, PostgreSQL keeps microseconds, and the note a write returned did not equal the note the list read back (seen in CI, not on macOS).

## Results

```
$ ./gradlew --project-dir s10-list-from-own-table clean check --no-build-cache
BUILD SUCCESSFUL in 14s
```

10 tests pass; none is disabled.

### 1. Read-your-own-write: works, with no position code

`OwnTableTest.theListShowsEveryWriteRightAfterIt`, a smoke check: 100 times, add a note and read the list, then edit it and read the list. Every read shows the write it follows. The write commits before the method returns, and the next read sees the commit; the slice has no position code.

### 2. A copy kept from an event

**What the user sees right after the write.** The own list has the write; the copy may not. `CopyTest.rightAfterTheWriteTheOwnListHasItAndTheCopyMayNot` holds back the copy (a table lock on `note_copy`), writes, and finds the note in the own list and not in the copy for a full second, with `caughtUpTo(note.savedAt())` false; after the lock ends, `caughtUpTo` turns true and the copy has the note. Without a hold, the copy was missing right after the write in almost every case (printed, not asserted: 199 or 200 of 200 sequential writes in each of six runs on 2026-12-11).

**How far the copy lags.** `CopyTest.aScreenThatAsksForItsKeyUntilItIsThereSeesEveryWrite` asserts only that every copy arrives within 5 s. Printed for 200 writes, one at a time, on 2026-12-11: median 2.8 to 13.5 ms, p99 9.4 to 59 ms, max 23 to 193 ms over six runs. That is the normal case. The framework gives no upper bound: a copy whose listener fails waits for the resend job, about its `min-age` plus one job interval (S9 proposes 1 minute each), and an abandoned one never arrives (S9, section 3).

**A screen that waits for its own write needs only the key.** `Notes.add` returns the note, so the screen asks `Board.has(id)` until it is true: 3 lines over Spring Data's `existsById`. The same test waits so for each of its 200 writes.

**A changed note replaces its copy.** `CopyTest.anEditOfANoteWhoseCopyExistsReplacesTheCopy`: once the copy exists, an edit makes `board.list()` show the new text at version 1.

**"Everything up to my last write" needs more than the last key.** Copies are made one event at a time, on separate threads, so the last key in the copy says nothing about earlier ones. `CopyTest.theLastKeyCopiedDoesNotMeanTheEarlierOnesAreAndThePublicationTableTellsWhen`: a check constraint makes the first of five copies fail; the last note is in the copy and the first is not. `Board.caughtUpTo(last.savedAt())` is false while the first publication is failed, and `caughtUpTo` a microsecond before the first note is true. After the constraint goes and Modulith resends the event, `caughtUpTo(last.savedAt())` turns true, and at that moment the first note is in the copy.

`caughtUpTo(T)` asks `EventPublicationRegistry.findIncompletePublications()` whether any publication for the board's listener (`board.note-copier`, so another slice's `NoteSaved` listener cannot hold it back) carries a note saved at or before `T`. No own table, counter or watermark. A completed publication means a committed copy, because with `spring.modulith.events.completion=in-listener`, the default, the completion is written in the listener's own transaction (read in the jar, as S9 section 6).

**`caughtUpTo` covers only the caller's own writes, already committed.** Its limits, in one list:

- **A write not yet committed is invisible.** A note that another request saved earlier but has not committed has no publication yet. `CopyTest.caughtUpToDoesNotWaitForAnEarlierNoteThatIsNotCommittedYet`: one transaction holds an earlier note open, `caughtUpTo(own.savedAt())` for a later own write is true, and the held note's copy is missing. The caller's own writes are committed when its requests return, so they are covered.
- **Clock skew is the same gap across instances** (reasoning): `T` comes from the JVM clock of the instance that wrote, so a note written on another instance with a clock behind may be skipped. A user whose requests all go to one instance is not affected.
- **An abandoned copy is hidden.** An abandoned publication is not incomplete, so `caughtUpTo` says true while that copy is missing (read in `spring-modulith-events-jdbc-2.2.0.jar`, `JdbcEventPublicationRepositoryV2`: `COMPLETION_DATE IS NULL OR STATUS NOT IN ('COMPLETED', 'ABANDONED')`). Abandoned copies need their own alert, from `AbandonedEventPublications` / `FailedEventPublications` or from monitoring of the publication table.
- **A failed copy keeps it false** until the resend; a screen needs its own time limit.
- **Cost.** It loads every open publication on each call (same query). That is fine only while the backlog of open publications is small and screens poll at a sensible interval, for example a few times a second at most.
- **Not public API.** `EventPublicationRegistry` is in `org.springframework.modulith.events.core`, not in the events API; the starter has it at runtime only (observed in the build).

**Is a counter still needed? Yes, in two cases.**

- **(a) An incremental reader.** A reader that fetches only rows newer than the newest it has seen, by time or by a sequence number, misses a row saved earlier but committed later. `OwnTableTest.aReaderThatKeepsTheNewestTimeItSawMissesALateCommit`: a slow request saves "early", a second request saves and commits "late", the reader sees only "late" and keeps its time; then "early" commits with an earlier time, and the reader's next "newer than" read never shows it. The full list has both. Creation order is not commit order, on the own table and on the copy alike.
- **(b) A global "caught up as of T".** A reader that must know that everything committed by anyone up to a point is reflected cannot use `caughtUpTo`, for the reason `CopyTest.caughtUpToDoesNotWaitForAnEarlierNoteThatIsNotCommittedYet` shows.

Reasoning, not tested: a database sequence has the same gap, since it is taken at insert, not at commit. A position handed out in commit order closes it, for example a counter row that writers update one at a time. A PostgreSQL alternative without serializing writers: store `pg_current_xact_id()` with each row, and let a reader read only up to `pg_snapshot_xmin(pg_current_snapshot())`, below which no transaction is still open.

### 3. Restart and repeated delivery: the copy stays correct

- **An unfinished event sent twice at once after a restart.** `RedeliveryTest.anUnfinishedEventSentTwiceAtOnceAfterARestartLeavesOneCopy`: in a first application the copy fails (a check constraint) and the application stops with the publication `FAILED`. A second application on the same database lifts the constraint, holds the copy table, and resends the publication twice, the way S9 does: one `resubmit` reads the list of failed publications and waits in its filter before it claims the entry; a second `resubmit` claims and starts it; then the first claims it too, because the claim also succeeds on a publication already in progress. PostgreSQL shows two copy inserts waiting at once (`pg_stat_activity`). Released, both finish: one copy row with the right text, the publication `COMPLETED` with `completion_attempts=3` (printed).
- **An older version sent again after a newer one.** `RedeliveryTest.anOlderVersionSentAgainAfterANewerOneLeavesTheNewerCopy`: the copy of version 0 fails, the edit's version 1 is copied, then version 0 is resent and handled. The copy keeps version 1, because the upsert changes a row only for a higher version. Without the `WHERE note_copy.version < EXCLUDED.version` guard this test fails, with the old text at version 0 in the copy.

So a plain upsert by key is enough for rows that are only ever added; rows that change need the per-row version as a guard, and Spring Data's `@Version` already counts it. Spring Data JDBC 4.2's own `JdbcAggregateOperations.upsert(T)` cannot carry that guard: its PostgreSQL form is `INSERT INTO %s (%s) VALUES (%s) ON CONFLICT (%s) DO UPDATE SET %s`, with no `WHERE` (read in `spring-data-relational-4.2.0.jar`, `UpsertStatementRenderers$Postgres`). It is enough for rows that are only ever added.

### 4. Own main-code lines

`wc -l` over `src/main`, on 2026-12-11. There are no test-only stand-ins in `src/main`. `V1__event_publication.sql` (18 lines) is Modulith's documented schema, copied, and counted in no variant.

| Variant | Files (lines) | Own lines |
|---|---|---|
| A. List from the own table, read-your-own-write | `ListApplication` 12, `Note` 20, `NoteRepository` 10, `Notes` 33 (without its 8 event lines), `V2__note.sql` 9 | **84** |
| B. Copy from the event, written by key and version; a screen waits for its key | `NoteSaved` 8, the event lines of `Notes` 8, `NoteCopy` 9, `NoteCopyRepository` 21, `NoteCopier` 20, `Board` 24 (with `has`, 3 of them), `V3__note_copy.sql` 8; plus [S9's resend job](../s9-event-resubmission/src/main/java/example/resubmission/ResubmitJob.java), 31, not in this build | **98** (+31) |
| C. A screen waits for "all my writes up to my last one" | `Board.caughtUpTo` with its imports and field, 15; the listener id constant in `NoteCopier`, 2; one build line | **18** |
| D. Own position machinery (counter table, applied positions, watermark, position header) | not built: needed only for the two cases in 2 | **0** |

## Recommendation

- **The slice's own list: read the own table.** Spring Data JDBC and a transactional write are enough; no position code.
- **A copy in another slice:** an `@ApplicationModuleListener` that upserts by key with the source row's `@Version` as guard, plus S9's resend job. A screen that waits for its own write polls the copy by the key the write returned (3 lines). A screen that waits for all of the caller's own writes up to the last one asks `caughtUpTo` (18 lines), within the limits in 2, with an alert for abandoned copies.
- **Heavier position machinery is justified exactly when** (a) a reader reads incrementally, "only rows newer than I saw", and must not miss a row (a change feed, a push stream that resumes, a cache that applies only new rows), or (b) a reader must know that everything committed by anyone up to a point is reflected (a global "caught up as of T"); and re-reading the whole list or a known set of keys is not an option. `caughtUpTo` covers only the caller's own writes. Reasoned, not tested: the same holds when the copy lives where the publication registry cannot be read (another database or process).

## What is not proven

- HTTP and a browser: the screen is test code calling services (reasoning: HTTP adds no ordering).
- `caughtUpTo` across instances with skewed clocks, with abandoned publications, and under a large backlog: reasoned or read, not tested.
- The listener-id filter in `caughtUpTo`: no test has a second `NoteSaved` listener. The tests show only that the filter matches the board's own publications (otherwise `caughtUpTo` would never be false).
- The commit-ordered position and the `pg_current_xact_id()` alternative: reasoned, not built.
- The longest wait for a failed copy comes from S9's settings, not measured here.
- A reader that reads "newer than the newest seen, minus a margin", and drops what it already has by key, may avoid a counter if transactions have a bounded length: reasoned, not tested.
