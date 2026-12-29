# s9: Failed event publications are re-sent and abandoned, and their effect happens once

Run on 2026-12-08, macOS, JDK 25.0.2, Docker 29.5.2.

## Question

Does Spring Modulith 2.2's failed-publication path work as the blueprint plans, without `republish-outstanding-events-on-restart`? The plan: the staleness check marks stuck publications failed, one `@Scheduled` job calls `FailedEventPublications.resubmit(ResubmissionOptions.defaults().withMinAge(...))`, and `spring.modulith.events.resubmission.abandon-after-attempts` ends the retries.

1. Staleness: does a publication become failed after `spring.modulith.events.staleness.*`, for a listener that throws and one that hangs? Does the check need `@EnableScheduling`?
2. Resubmit: once the listener works again, is the failed publication handled?
3. Abandon: is a publication abandoned on its Nth failed attempt without `applyAbandonPolicy()`? Do staleness failures count? What does `AbandonedEventPublications.findAll()` return?
4. A listener that only hangs never throws. Does the job send it again and again, and does `applyAbandonPolicy()` in the job stop that?
5. All of it with `spring.modulith.events.completion-mode=update`: what does an abandoned publication look like?
6. Once only: does the listener's effect happen exactly once, enforced by a unique constraint, under a double delivery, a hanging listener sent again, a restart during processing, two instances, and settings that race?

**Overall result: works with two workarounds.** The job must call `applyAbandonPolicy()` before `resubmit(...)`, or a hanging listener is sent again forever (see 4). The application needs its own `@EnableScheduling`; Spring Modulith Moments switch it on too, but a slice that turns Moments off (as S8's start-alone test does) loses the staleness check silently (see 1). The effect happens once when the listener writes it with `INSERT ... ON CONFLICT DO NOTHING` on a unique key (see 6).

## Research it comes from

No research note; the Spring Modulith 2.2.0 jars, read on 2026-12-08.

## Layout and versions

One Gradle module. `WorkListener` is an `@ApplicationModuleListener` for `WorkRequested(UUID id)`; it asks `ListenerBehaviour` what to do for that event id (succeed, throw, hang until released, or hold after its commit until released), then writes its effect, one row in `resubmission_effect` keyed by the event id, with `ON CONFLICT DO NOTHING`. `ResubmitJob` is the scheduled job: `applyAbandonPolicy()` (switchable), then `resubmit(...)`; it carries `@EnableScheduling`. The migrations are S8's shared event-table migration (`__root`), copied, and the effect table. Each test class has its own context and PostgreSQL (`postgres:18-alpine`, Testcontainers); `OnceOnlyTest` starts its applications itself, as `Instance`s, on one PostgreSQL that outlives them.

Spring Boot 4.2.0 and Spring Modulith 2.2.0 (latest on Maven Central, checked 2026-12-07, as S8); Awaitility 4.3.0 and Testcontainers 2.0.5, managed by Boot; Gradle 9.9.3, the shared wrapper.

Test settings (`src/test/resources/application.yml`): staleness `published`, `processing` and `resubmitted` 2 s, `check-interval` 500 ms; job every 1 s with `min-age` 1 s; `abandon-after-attempts` (N) 3; completion mode `update`; Moments off; one scheduler thread, which is Boot's default, set explicitly. The exact call counts below rely on it: with more threads, or with `spring.threads.virtual.enabled=true`, which switches to `SimpleAsyncTaskScheduler`, the staleness check and the job can run at the same time, and the hanging case may take N + 1 calls (not tested).

## Results

```
$ ./gradlew --project-dir s9-event-resubmission clean check
BUILD SUCCESSFUL in 2m 6s
```

21 tests pass; none is disabled.

### 1. Staleness: works for a hanging listener; needs scheduling

- **Throwing listener:** failed at once by the listener's own error handling, not by staleness. `StalenessTest.aThrowingListenerIsFailedAtOnceNotByStaleness`: `FAILED after 114 ms`, `completion_attempts=1`, `completion_date` null.
- **Hanging listener:** `PROCESSING`, then `FAILED` once `processing` has passed. `StalenessTest.aHangingListenerIsFailedByStalenessAfterTheProcessingTime`: `FAILED after 2590 ms`, `completion_attempts=1`. The hanging call itself keeps running (see "The cost of a hang").
- **Scheduling:** the check is a `SchedulingConfigurer` (`StalenessMonitorConfiguration`, read in the 2.2.0 jar), so it runs only under `@EnableScheduling`. `DefaultsTest.withoutEnableSchedulingStalenessNeverMarksAHangingListenerFailed`: no job, Moments off, no `ScheduledAnnotationBeanPostProcessor`, and the hanging publication stays `PROCESSING` for 5 s. `MomentsTest.modulithMomentsSwitchSchedulingOnSoStalenessRuns`: no job, Moments on (the default with `spring-modulith-starter-jdbc`), and the hanging publication is `FAILED` within 6 s.

`.published` was not exercised: the listener starts at once here. It applies to a publication whose listener never starts.

### 2. Resubmit: works

`ResubmitTest.aFailedPublicationIsHandledOnceTheListenerWorksAgain`: the listener throws, the publication is `FAILED`; the listener is switched to succeed, and the next job run completes it: `status=COMPLETED, completion_attempts=2`, two listener calls.

`MinAgeTest.minAgeCountsFromThePublicationNotFromTheLastFailure`, with `min-age` 3 s and a throwing listener: the first resubmission comes 3042 ms after publishing, the second 1018 ms after the first. So `min-age` counts from the publication, not from the last failure: it keeps a fresh publication out, and is no back-off.

### 3. Abandon: the recommended job abandons after N calls

- **With the recommended job** (`applyAbandonPolicy()`, then `resubmit`), a throwing listener is abandoned after N calls: `AbandonPolicyInJobTest.applyAbandonPolicyAbandonsAThrowingListenerAfterNCalls`, N = 3, 3 calls, `completion_attempts=3`, no call after that. The policy reads the stored count and abandons the publication before the next resubmission.
- **Without `applyAbandonPolicy()`**, the listener's own failure handling abandons it, one call later: `ResubmitTest.aThrowingListenerIsAbandonedWithoutApplyAbandonPolicy`, N = 3, 4 calls, `completion_attempts=4`, no call after that. With N = 1 the first failure abandons it (`DefaultsTest.inDeleteModeAnAbandonedPublicationIsDeletedAndNotFound`). So without the policy: N + 1 calls for N >= 2, 1 call for N = 1. Why, read in the jar, not tested: the column starts at 1 and each resubmission adds 1 in the database, but the check after a failed call reads the count the publication had when it was loaded, before that increment (`DefaultEventPublicationRegistry.markFailedOrAbandoned`).
- **Staleness failures count as attempts, but never abandon by themselves.** `ResubmitTest.aHangingListenerIsSentAgainAndAgainAndNeverAbandoned` reaches `completion_attempts=6` from staleness failures alone and is never abandoned; `AbandonPolicyInJobTest.applyAbandonPolicyStopsTheHangingLoop` abandons the same kind of publication at 3. Read in the jar, not tested: the staleness check marks a publication failed directly, without the abandon check.
- **`findAll()`** returns the abandoned publication, with status `ABANDONED`; the tests look only at their own event's entry.

### 4. Hanging listener: loops; `applyAbandonPolicy()` first stops it

- `ResubmitTest.aHangingListenerIsSentAgainAndAgainAndNeverAbandoned`: `completion_attempts=6`, 6 calls, all still hanging, never abandoned, with N = 3.
- `AbandonPolicyInJobTest.applyAbandonPolicyStopsTheHangingLoop`: abandoned at `completion_attempts=3` after 3 calls, with no call after that.
- **The order matters.** `SwappedOrderTest.resubmitBeforeApplyAbandonPolicyNeverAbandonsAHangingListener`: a job that calls `resubmit(...)`, then `applyAbandonPolicy()`, reaches `completion_attempts=6` without an abandon, and `findAll()` has no entry for it. `applyAbandonPolicy()` looks only at `FAILED` publications, and `resubmit(...)` has just moved every eligible one to `RESUBMITTED`.

### The cost of a hang

- **Tested:** staleness does not stop a hanging call. `ResubmitTest.aHangingListenerIsSentAgainAndAgainAndNeverAbandoned` has 6 calls of one event hanging at once, each on its own executor thread.
- **Not tested:** with N attempts a hung event holds up to N threads, and once the pool is full, healthy listeners queue behind them. So the blueprint's spec bounds a listener's run time (for example a transaction or statement timeout) and sizes the executor.
- **Computed:** before a hung publication is abandoned, about N × (`processing` + `check-interval` + job interval) passes: 3 × (10 + 1 + 1) min, about 36 minutes with the values proposed below.

### 5. Completion mode `update`: an abandoned publication stays, marked, but not for good

All tests except `DefaultsTest` use `update`. An abandoned row keeps its attempts and gets `status=ABANDONED` and a `completion_date` (the time it was abandoned): `{status=ABANDONED, completion_attempts=3, completion_date=2026-12-08 09:28:34.514966}`. A failed row has `completion_date` null (see 1).

**`ABANDONED` is not final.** `AbandonPolicyInJobTest.applyAbandonPolicyStopsTheHangingLoop` then releases the hanging calls: one of them finishes and turns the row from `ABANDONED` to `COMPLETED`. Completing a publication does not check its status.

With the default, `delete`, an abandoned publication is deleted like a completed one, and `findAll()` returns nothing (`DefaultsTest.inDeleteModeAnAbandonedPublicationIsDeletedAndNotFound`).

### 6. Once only: works, with the effect written under a unique key

All in `OnceOnlyTest`, with the default completion timing unless named. "Calls" counts listener calls, "duplicates" the calls whose insert found the row already there.

- **Double delivery, default timing.** `withCompletionInTheListenerTheEffectAndTheCompletionCommitTogether` holds the call after its commit and finds the row already `COMPLETED`, with no second call in 4 s. Why, read in the jar, not tested: with `spring.modulith.events.completion=in-listener` (the default), `InTransactionCompletionRegisteringAdvisor` marks the publication completed in the listener's own transaction, just before it commits.
- **Double delivery, `in-interceptor`.** Completion comes in a new transaction after the listener's commit. A `TransactionSynchronization.afterCommit` that waits opens that window: `withCompletionAfterTheListenerADeliveryBetweenCommitAndCompletionIsAbsorbed` sees the effect written and the row still `PROCESSING`; staleness and the job send it again. Result: 2 calls, 1 duplicate, 1 effect, `COMPLETED`; the held call, released, leaves it `COMPLETED`.
- **Handling the duplicate.** `ON CONFLICT DO NOTHING` neither throws nor fails the transaction, so the second call completes the publication. With a plain `INSERT` the second call would throw before it counts as a duplicate, so the `in-interceptor` test and `aHangingListenerAndItsSecondCopyBothFinishWithOneEffect` would fail. Not tested: PostgreSQL aborts a transaction after the failed insert, so catching `DuplicateKeyException` does not help; the publication then fails again on every resubmission until abandoned, if the first copy never completes it.
- **Hanging listener sent again.** `aHangingListenerAndItsSecondCopyBothFinishWithOneEffect`: staleness fails the hanging call, the job starts a second copy, both are released: 2 calls, 1 duplicate, 1 effect, `COMPLETED`. Not tested: if copy 1 has inserted but not yet committed, copy 2's insert waits on the row lock and holds a second thread until copy 1 ends.
- **Restart during processing, stuck call.** `aPublicationLeftInProcessingByAStoppedApplicationIsSentAgainAfterARestart`: the first application is closed while its call hangs and ignores interrupts, as a stuck call would. Read straight from the database after the close, the row is `PROCESSING`. A new application on the same database marks it failed after `processing`, sends it again and completes it: 1 call there, 1 effect. A graceful stop, where the interrupted call throws, is not examined.
- **Two instances can send a publication twice; the key keeps the effect once.** `twoInstancesMaySendAPublicationTwiceAndTheKeyAbsorbsIt`: two applications, both running the job every 100 ms, 50 failed publications. It asserts that both instances re-send, every event is re-sent at least once, every extra send is an absorbed duplicate, and one effect per event. Printed, not asserted, in six runs on 2026-12-08: b re-sent 20 to 24 of the 50, and 0, 0, 0, 0, 2 and 0 publications were sent twice, each extra send absorbed as a duplicate; one run on another machine saw 16 of 50 sent twice, 16 duplicates.
- **Two instances, every time.** `anInstanceWorkingFromAnOlderListSendsAPublicationTheOtherHasStarted` makes it happen every time: b reads the failed publication and waits in `withFilter(...)`, which runs before the claim; meanwhile a re-sends and starts it; then b claims and sends it too. 2 re-sent calls, 1 duplicate, 1 effect. The claim, `UPDATE ... SET STATUS = 'RESUBMITTED' ... AND STATUS != 'RESUBMITTED'`, also succeeds on a `PROCESSING` row (read in the jar).
- **Settings that race.** `aReSentListenerSlowerThanProcessingGetsASecondCopy`: a re-sent call of 4 s with `processing` 2 s and `resubmitted` 10 s gets a second copy (3 calls, 1 duplicate). `aReSentListenerFasterThanProcessingRunsOnceWhateverResubmittedIs`: `processing` 10 s, `resubmitted` 1 s, 2 calls, no duplicate. `processingCountsFromThePublicationSoWaitingForAThreadUsesItUp`: with one executor thread, a call that waited 4 s for it is marked failed with `processing` 5 s while it still runs, sooner than 5 s after it began (printed, not asserted: 947 to 1400 ms in three runs). Why, read in the jar, not tested: staleness compares `last_resubmission_date` (set to the publication date on insert), and marking a call `PROCESSING` sets no date.

**The rule:** `processing` must exceed the longest wait for a thread (bounded by `published` and `resubmitted`) plus the slowest listener run, for a first and a re-sent call alike. `min-age` plays no part, since it counts from the publication (see 2); `check-interval` only delays the copy.

**For the blueprint's spec, the effect guard.** Inferred, not tested here: (a) the unique key is per listener and event, or a business key; a key on the event id alone would make a second listener of the same event skip its work. (b) The guarded insert is the listener's first statement, and 0 rows inserted means return at once; this spike's `WorkListener` inserts last, because its insert is the effect. (c) Effects outside the database need idempotency keys downstream.

## Times for the blueprint's spec, and why

| Setting | Proposal | Why |
|---|---|---|
| `staleness.processing` | 10m | Longer than the longest wait for a thread (at most `published` or `resubmitted`) plus the slowest listener run, first or re-sent. Too short, and a slow but working call gets a second copy while it still runs (see 6). |
| `staleness.published`, `.resubmitted` | 5m | Time a call may wait for a free executor thread; `processing` must cover it too. |
| `staleness.check-interval` | 1m | Adds at most one interval to the times above. |
| job interval | 1m | Retries come once per run: there is no back-off. |
| job `min-age` | 1m | Counts from the publication, not the last failure (see 2), so it only keeps a fresh publication out. |
| `abandon-after-attempts` | 3 | With the recommended job, N calls for both a throwing and a hanging listener (see 3 and 4). |
| `completion-mode` | `update` | `delete` removes abandoned publications, so nobody sees them. |

The job calls `applyAbandonPolicy()` before `resubmit(...)`, the application has its own `@EnableScheduling`, and listeners have a bounded run time (see "The cost of a hang").

## Surprises

- **Without `applyAbandonPolicy()`, abandon comes one call after N** for a throwing listener; with it, at N (see 3).
- **Moments switch scheduling on**, so the staleness check works by accident until Moments are turned off (see 1).
- **`delete` mode deletes abandoned publications** (see 5).
- **`ABANDONED` is not final:** a hanging call that ends later completes the publication (see 5).
- **`resubmit` then `applyAbandonPolicy` never abandons a hanging listener**; the reverse order does (see 4).
- **Completion is marked inside the listener's transaction by default**, so a delivery after the effect's commit needs `in-interceptor` to happen at all (see 6).
- **Two instances can send the same publication twice**: the claim also succeeds on a row the other instance has started (see 6).
- **`processing` counts from the publication or resubmission, not from the start of the call**, so time spent waiting for a thread uses it up (see 6).
