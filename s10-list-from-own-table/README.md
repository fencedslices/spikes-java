# s10: A list from the slice's own table, without a position counter

Run on 2026-12-11, macOS, JDK 25.0.2, Docker 29.5.2.

## Question

Can a slice serve an always-correct list from its own table with Spring Data JDBC and Spring Modulith only, without its own event-position machinery: a gapless position counter table, an applied-positions table, a "caught-up" watermark, a position header the browser polls? The aim is the least own code that cannot be taken from Spring itself.

1. Read-your-own-write: a request writes through Spring Data JDBC, and the list reads the same table in the same slice. Is it correct right after the write, every time?
2. A second slice keeps a copy from an event (`@ApplicationModuleListener`, the JDBC event publication registry). What does the user see right after the write? How far can the copy lag? What does a screen that must wait for the copy need? Is any counter or watermark still needed, and when?
3. Restart and resend of an unfinished event: is the copy safe from repeated delivery when it is written by key?
4. How many own main-code lines does each variant take?

**Overall result: works, without any position machinery.** The own list needs no position code at all. The copy needs an upsert by key with a per-row version guard, the resend job from `s9-event-resubmission`, and for a screen that waits for "everything up to my last write", an 11-line question to Modulith's publication registry. A position counter is still needed in one situation, shown by a test: a reader that fetches only "what is newer than the newest I have seen" and must not miss a row.

## Research it comes from

Blueprint issue: list from the slice's own table, 2026-12-11. The Spring Modulith 2.2.0 jars, read on 2026-12-11. Double delivery itself is proven in [`s9-event-resubmission`](../s9-event-resubmission/), section 6; this spike reuses its approach and does not prove it again.

## Layout and versions

One Gradle module, two slices (Modulith application modules), checked by `SlicesTest.theBoardUsesOnlyTheNotesSlicesEvent` (`ApplicationModules.verify()`):

- `notes`: `Note` (a record with a database-made id and Spring Data's `@Version`), `NoteRepository` (`ListCrudRepository`), `Notes` (add, edit, list; publishes `NoteSaved` in the same transaction). Table `note`.
- `board`: `NoteCopier` (`@ApplicationModuleListener` for `NoteSaved`), `NoteCopyRepository` (one `@Query` upsert: `INSERT ... ON CONFLICT (id) DO UPDATE ... WHERE note_copy.version < EXCLUDED.version`), `Board` (list, `has(id)`, `caughtUpTo(savedAt)`). Table `note_copy`.
- `ResubmitJob`, as in S9: `applyAbandonPolicy()`, then `resubmit(...)`, with `@EnableScheduling`. The tests switch it off and resend themselves, at the moment they choose.

A "request" is one call of a `@Transactional` service method; HTTP adds nothing to the order of commit and read (reasoning). A "screen" is the test code that calls the services and polls.

Spring Boot 4.2.0 and Spring Modulith 2.2.0: the latest releases on Maven Central, checked 2026-12-11 (`maven-metadata.xml`: `release` 4.2.0 and 2.2.0, both from 2026-11-19), and the versions the other spikes use. Spring Data JDBC 4.2.0, Flyway 12.11.0, PostgreSQL driver 42.7.14, Testcontainers 2.0.5 and Awaitility 4.3.0, all managed by Boot; `postgres:18-alpine`; Gradle 9.9.3, the shared wrapper. Test settings: completion mode `update`, so the tests can read a publication's status; Moments off; the resend job off.

Three things found by failing builds on 2026-12-11: `-parameters`, or the upsert's named parameters do not bind (as in S6); `spring-modulith-events-core` on the compile classpath, for `EventPublicationRegistry`, which the starter puts on the runtime classpath only; and times cut to microseconds (`Note.now()`), because on Linux `Instant.now()` has nanoseconds, PostgreSQL keeps microseconds, and the note a write returns did not equal the note the list read back (seen in CI, not on macOS).

## Results

```
$ ./gradlew --project-dir s10-list-from-own-table clean check
BUILD SUCCESSFUL in 25s
```

8 tests pass; none is disabled.

### 1. Read-your-own-write: works, with no position code

`OwnTableTest.theListShowsEveryWriteRightAfterIt`: 300 times, add a note and read the list, then edit the note and read the list. Every read shows the write it follows: the new note, with the list one longer, and the edited text in place of the old. The slice has no position code; the write commits before the method returns, and the next read sees the commit.

### 2. A copy kept from an event

**What the user sees right after the write.** The own list has the write; the copy may not. `CopyTest.rightAfterTheWriteTheOwnListHasItAndTheCopyMayNot` holds back the copy (a table lock on `note_copy`), writes, and finds the note in the own list and not in the copy for a full second; after the lock ends, the copy has it. Without a hold, the copy was missing right after the write in almost every case (printed, not asserted: 200 of 200, 199 of 200 and 199 of 200 sequential writes in three runs on 2026-12-11).

**How far the copy lags.** `CopyTest.aScreenThatAsksForItsKeyUntilItIsThereSeesEveryWrite` asserts only that every copy arrives within 5 s. Printed, on 2026-12-11, two runs:

| | run 1 | run 2 |
|---|---|---|
| one write at a time, 200 writes: median | 3.2 ms | 13.5 ms |
| p99 | 13.9 ms | 59 ms |
| max | 34 ms | 193 ms |
| 500 writes in a row: all copied after the last write | 5 ms | 13 ms |

That is the normal case. The framework gives no upper bound: a copy whose listener fails waits for the resend job, about `min-age` plus one job interval (S9 proposes 1 minute each), and an abandoned one never arrives (S9, section 3).

**A screen that waits for its own write needs only the key.** `Notes.add` returns the note, so the screen knows the key and asks `Board.has(id)` until it is true. Own code: `has`, 3 lines over Spring Data's `existsById`. Tested by the same test: 200 writes, each one waited for by key, all seen.

**"Everything up to my last write" needs more than the last key.** Copies are made one event at a time, on separate threads, so the last key in the copy says nothing about earlier ones. `CopyTest.theLastKeyCopiedDoesNotMeanTheEarlierOnesAreAndThePublicationTableTellsWhen`: a check constraint makes the first of five copies fail; the last note is in the copy and the first is not. The publication registry tells the truth: `Board.caughtUpTo(last.savedAt())` is false while the first publication is failed. After the constraint goes and Modulith resends it, `caughtUpTo` becomes true, and at that moment the first note is in the copy, with all five in order.

`caughtUpTo` asks `EventPublicationRegistry.findIncompletePublications()` whether any `NoteSaved` saved at or before the given time is still incomplete. No own table, counter or watermark. It holds because the copy and the completion of its publication commit in one transaction, the default `completion=in-listener` (read in the jar, as S9 section 6). Its limits, reasoned or read, not tested:

- `EventPublicationRegistry` is in `org.springframework.modulith.events.core`, not in the events API, and the starter has it at runtime only (observed in the build above). Its query loads every incomplete publication (read in `spring-modulith-events-jdbc-2.2.0.jar`, `JdbcEventPublicationRepositoryV2`: `COMPLETION_DATE IS NULL OR STATUS NOT IN ('COMPLETED', 'ABANDONED')`), which is cheap only while few publications are open.
- An abandoned publication is not incomplete, so `caughtUpTo` says true while that copy is missing (read in the same query).
- It compares times from the JVM clock: two instances with skewed clocks could report "caught up" before a write made on the other instance is copied. A user whose requests go to one instance is not affected.
- A failed copy keeps it false until the resend; a screen needs its own time limit.

**Is any counter still needed? Yes, in one situation.** A reader that fetches only rows newer than the newest it has seen, by time or by a sequence number, misses a row that was saved earlier but committed later. `OwnTableTest.aReaderThatKeepsTheNewestTimeItSawMissesALateCommit`: a slow request saves "early", a second request saves and commits "late", the reader sees only "late" and keeps its time; then "early" commits, with an earlier time, and the reader's next "newer than" read never shows it. The full list has both. This is the same on the own table and on the copy, because creation order is not commit order. A database sequence has the same gap (reasoning: it is taken at insert, not at commit). Only a position given out in commit order, which in PostgreSQL means one writer at a time on a counter row, closes it.

### 3. Restart and repeated delivery: the copy stays correct

- **An unfinished event sent twice at once after a restart.** `RedeliveryTest.anUnfinishedEventSentTwiceAtOnceAfterARestartLeavesOneCopy`: in a first application the copy fails (a check constraint) and the application stops with the publication `FAILED`. A second application on the same database lifts the constraint, holds the copy table, and resends the publication twice with S9's "older list" approach: one `resubmit` reads the failed publication and waits in its filter, a second `resubmit` claims and sends it, then the first claims and sends it too. PostgreSQL shows two copy inserts waiting at once (`pg_stat_activity`). Released, both finish: one copy row with the right text, the publication `COMPLETED` with `completion_attempts=3` (printed).
- **An older version sent again after a newer one.** `RedeliveryTest.anOlderVersionSentAgainAfterANewerOneLeavesTheNewerCopy`: the copy of version 0 fails, the edit's version 1 is copied, then version 0 is resent and handled. The copy keeps version 1 and its text, because the upsert changes a row only for a higher version. **Manual try**, 2026-12-11: without the `WHERE note_copy.version < EXCLUDED.version` guard, this test fails, and the copy shows the old text with version 0. A mutation check, so it is not kept in CI.

So "written by key" is enough for notes that are only added; for notes that change, the key needs the per-row version, which Spring Data's `@Version` already counts. No own counter is needed: the version orders changes of one row, which is all the copy compares.

### 4. Own main-code lines

`wc -l` over `src/main`, on 2026-12-11. There are no test-only stand-ins in `src/main`. `V1__event_publication.sql` (18 lines) is Modulith's documented schema, copied, and counted in no variant.

| Variant | Files (lines) | Own lines |
|---|---|---|
| A. List from the own table, read-your-own-write | `ListApplication` 12, `Note` 20, `NoteRepository` 10, `Notes` 33 (without its 8 event lines), `V2__note.sql` 9 | **84** |
| B. Copy from the event, written by key and version; a screen waits for its key | `NoteSaved` 8, the event lines of `Notes` 8, `NoteCopy` 9, `NoteCopyRepository` 21, `NoteCopier` 20, `Board` 24 (with `has`, 3 of them), `V3__note_copy.sql` 8, `ResubmitJob` 31 | **129** |
| C. A screen waits for "everything up to my last write" | `Board.caughtUpTo` with its imports and field, 11; one build line | **12** |
| D. Own position machinery (counter table, applied positions, watermark, position header) | not built: no test needed it, except the incremental reader in 2 | **0** |

## Recommendation

- **A list in the slice that writes: read the own table.** Spring Data JDBC and a transactional write are enough; no position code (84 lines, all of them the slice's ordinary code).
- **A copy in another slice:** an `@ApplicationModuleListener` that upserts by key with the source row's `@Version` as guard, plus S9's resend job. A screen that waits for its own write polls the copy by the key the write returned (3 lines). A screen that must wait for everything up to its last write asks the publication registry (`caughtUpTo`, 12 lines), within the limits listed in 2.
- **Heavier position machinery is justified exactly when a reader reads incrementally, "only what is newer than what I have seen", and must not miss a row** (for example a change feed, a push stream that resumes, or a cache that applies only new rows), and re-reading the whole list or a key set is not an option. `OwnTableTest.aReaderThatKeepsTheNewestTimeItSawMissesALateCommit` shows that time order is not commit order. Reasoned, not tested: the same holds when the copy lives where the publication registry cannot be read (another database or process), because `caughtUpTo` then has nothing to ask.

## What is not proven

- HTTP and a browser: the screen is test code calling services (reasoning: HTTP adds no ordering).
- `caughtUpTo` across instances with skewed clocks, with abandoned publications, and under a large backlog: reasoned or read, not tested.
- The time-based limit for a failed copy comes from S9's settings, not measured here.
- A reader that reads "newer than the newest seen, minus a margin", and drops what it already has by key, may avoid a counter if transactions have a bounded length: reasoned, not tested.
