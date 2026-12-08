# s9: Failed event publications are re-sent and abandoned

Run on 2026-12-08, macOS, JDK 25.0.2, Docker 29.5.2. From blueprint issue #27, first half.

## Question

Does Spring Modulith 2.2's failed-publication path work as the blueprint plans, without `republish-outstanding-events-on-restart`? The plan: the staleness check marks stuck publications failed, one `@Scheduled` job calls `FailedEventPublications.resubmit(ResubmissionOptions.defaults().withMinAge(...))`, and `spring.modulith.events.resubmission.abandon-after-attempts` ends the retries.

1. Staleness: does a publication become failed after `spring.modulith.events.staleness.*`, for a listener that throws and one that hangs? Does the check need `@EnableScheduling`?
2. Resubmit: once the listener works again, is the failed publication handled?
3. Abandon: is a publication abandoned on its Nth failed attempt without `applyAbandonPolicy()`? Do staleness failures count? What does `AbandonedEventPublications.findAll()` return?
4. A listener that only hangs never throws. Does the job send it again and again, and does `applyAbandonPolicy()` in the job stop that?
5. All of it with `spring.modulith.events.completion-mode=update`: what does an abandoned publication look like?

Exactly-once effects, a restart during processing, two instances and racing settings are left to a later spike in this build.

**Overall result: works with two workarounds.** The job must call `applyAbandonPolicy()` before `resubmit(...)`, or a hanging listener is sent again forever (see 4). The application needs its own `@EnableScheduling`; Spring Modulith Moments switch it on too, but a slice that turns Moments off (as S8's start-alone test does) loses the staleness check silently (see 1).

## Research it comes from

None; blueprint issue #27 and the Spring Modulith 2.2.0 jars, read on 2026-12-08.

## Layout and versions

One Gradle module. `WorkListener` is an `@ApplicationModuleListener` for `WorkRequested(UUID id)`; it asks `ListenerBehaviour` what to do for that event id: succeed, throw, or hang until released. `ResubmitJob` is the scheduled job: `applyAbandonPolicy()` (switchable), then `resubmit(...)`; it carries `@EnableScheduling`. The migration is S8's `__root` event table, copied. Each test class has its own context and PostgreSQL (`postgres:18-alpine`, Testcontainers).

Spring Boot 4.2.0 and Spring Modulith 2.2.0 (latest on Maven Central, checked 2026-12-07, as S8); Awaitility 4.3.0 and Testcontainers 2.0.5, managed by Boot; Gradle 9.9.3, the shared wrapper.

Test settings (`src/test/resources/application.yml`): staleness `published`, `processing` and `resubmitted` 2 s, `check-interval` 500 ms; job every 1 s with `min-age` 1 s; `abandon-after-attempts` (N) 3; completion mode `update`; Moments off; one scheduler thread. The exact call counts below rely on that one thread: with more, the staleness check and the job can run at the same time, and the hanging case may take N + 1 calls (not tested).

## Results

```
$ ./gradlew --project-dir s9-event-resubmission clean check
BUILD SUCCESSFUL in 1m 27s
```

12 tests pass; none is disabled.

### 1. Staleness: works for a hanging listener; needs scheduling

- **Throwing listener:** failed at once by the listener's own error handling, not by staleness. `StalenessTest.aThrowingListenerIsFailedAtOnceNotByStaleness`: `FAILED after 114 ms`, `completion_attempts=1`, `completion_date` null.
- **Hanging listener:** `PROCESSING`, then `FAILED` once `processing` has passed. `StalenessTest.aHangingListenerIsFailedByStalenessAfterTheProcessingTime`: `FAILED after 2590 ms`, `completion_attempts=1`. The hanging call itself keeps running (see "The cost of a hang").
- **Scheduling:** the check is a `SchedulingConfigurer` (`StalenessMonitorConfiguration`, read in the 2.2.0 jar), so it runs only under `@EnableScheduling`. `DefaultsTest.withoutEnableSchedulingStalenessNeverMarksAHangingListenerFailed`: no job, Moments off, no `ScheduledAnnotationBeanPostProcessor`, and the hanging publication stays `PROCESSING` for 5 s. `MomentsTest.modulithMomentsSwitchSchedulingOnSoStalenessRuns`: no job, Moments on (the default with `spring-modulith-starter-jdbc`), and the hanging publication is `FAILED` within 6 s.

`.published` was not exercised: the listener starts at once here. It applies to a publication whose listener never starts.

### 2. Resubmit: works

`ResubmitTest.aFailedPublicationIsHandledOnceTheListenerWorksAgain`: the listener throws, the publication is `FAILED`; the listener is switched to succeed, and the next job run completes it: `status=COMPLETED, completion_attempts=2`, two listener calls.

`StalenessTest.minAgeCountsFromThePublicationNotFromTheLastFailure`, with `min-age` 3 s and a throwing listener: the first resubmission comes 3042 ms after publishing, the second 1018 ms after the first. So `min-age` counts from the publication, not from the last failure: it keeps a fresh publication out, and is no back-off.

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

Staleness marks a publication failed, but it does not stop the hanging call. Each attempt of a hung event keeps holding its executor thread, so a hung event holds up to N threads; once the pool is full, healthy listeners queue behind them. The SPEC must bound a listener's run time (for example a transaction or statement timeout) and size the executor. Before a hung publication is abandoned, about N × (`processing` + `check-interval` + job interval) passes: about 20 minutes with the values proposed below.

### 5. Completion mode `update`: an abandoned publication stays, marked, but not for good

All tests except `DefaultsTest` use `update`. An abandoned row keeps its attempts and gets `status=ABANDONED` and a `completion_date` (the time it was abandoned): `{status=ABANDONED, completion_attempts=3, completion_date=2026-12-08 09:28:34.514966}`. A failed row has `completion_date` null (see 1).

**`ABANDONED` is not final.** `AbandonPolicyInJobTest.applyAbandonPolicyStopsTheHangingLoop` then releases the hanging calls: one of them finishes and turns the row from `ABANDONED` to `COMPLETED`. Completing a publication does not check its status.

With the default, `delete`, an abandoned publication is deleted like a completed one, and `findAll()` returns nothing (`DefaultsTest.inDeleteModeAnAbandonedPublicationIsDeletedAndNotFound`).

## Times for the SPEC, and why

| Setting | Proposal | Why |
|---|---|---|
| `staleness.processing` | 5m | Longer than the slowest normal listener run. Too short, and a slow but working listener is failed and sent again while it still runs. |
| `staleness.published`, `.resubmitted` | 5m | Time a call may wait for a free executor thread. |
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
