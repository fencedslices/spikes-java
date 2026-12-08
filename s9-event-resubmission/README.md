# s9: Failed event publications are re-sent and abandoned

Run on 2026-12-08, macOS, JDK 25.0.2, Docker 29.5.2. From blueprint issue #27, first half.

## Question

Does Spring Modulith 2.2's failed-publication path work as the blueprint plans, without `republish-outstanding-events-on-restart`? The plan: the staleness check marks stuck publications failed, one `@Scheduled` job calls `FailedEventPublications.resubmit(ResubmissionOptions.defaults().withMinAge(...))`, and `spring.modulith.events.resubmission.abandon-after-attempts` ends the retries.

1. Staleness: does a publication become failed after `spring.modulith.events.staleness.*`, for a listener that throws and one that hangs? Does the check need `@EnableScheduling`?
2. Resubmit: once the listener works again, is the failed publication handled?
3. Abandon: is a publication abandoned on its Nth failed attempt without `applyAbandonPolicy()`? Do staleness failures count? What does `AbandonedEventPublications.findAll()` return?
4. A listener that only hangs never throws. Does the job send it again and again, and does `applyAbandonPolicy()` in the job stop that?
5. All of it with `spring.modulith.events.completion-mode=update`: what does an abandoned publication look like?

Exactly-once effects, a restart during processing, two instances and racing settings are left to a later spike in this build; the effect table (`resubmission_effect`, unique on the event id) is there for it.

**Overall result: works with two workarounds.** The job must call `applyAbandonPolicy()` before `resubmit(...)`, or a hanging listener is sent again forever (see 4). The application needs its own `@EnableScheduling`; Spring Modulith Moments switch it on too, but a slice that turns Moments off (as S8 does) loses the staleness check silently (see 1).

## Layout and versions

One Gradle module. `WorkListener` is an `@ApplicationModuleListener` for `WorkRequested(UUID id)`; it asks `ListenerBehaviour` what to do for that event id (succeed, throw, or hang until released), then inserts the id into `resubmission_effect`. `ResubmitJob` is the scheduled job and carries `@EnableScheduling`. The migrations are S8's `__root` event table, copied, and the effect table. Each test class has its own context and PostgreSQL (`postgres:18-alpine`, Testcontainers).

Spring Boot 4.2.0 and Spring Modulith 2.2.0 (latest on Maven Central, checked 2026-12-07, as S8); Awaitility 4.3.0 and Testcontainers 2.0.5, managed by Boot; Gradle 9.9.3, the shared wrapper.

Test settings (`src/test/resources/application.yml`): staleness `published`, `processing` and `resubmitted` 2 s, `check-interval` 500 ms; job every 1 s with `min-age` 1 s; `abandon-after-attempts` 3; completion mode `update`; Moments off.

## Results

```
$ ./gradlew --project-dir s9-event-resubmission clean check
BUILD SUCCESSFUL in 59s
```

9 tests pass; none is disabled.

### 1. Staleness: works for a hanging listener; needs scheduling

- **Throwing listener:** failed at once by the listener's own error handling, not by staleness. `StalenessTest.aThrowingListenerIsFailedAtOnceNotByStaleness`: `FAILED after 104 ms`, `completion_attempts=1`.
- **Hanging listener:** `PROCESSING`, then `FAILED` once `processing` has passed. `StalenessTest.aHangingListenerIsFailedByStalenessAfterTheProcessingTime`: `FAILED after 2105 ms`, `completion_attempts=1`. The hanging call itself keeps running and holds its executor thread.
- **Scheduling:** the check is a `SchedulingConfigurer` (`StalenessMonitorConfiguration`, read in the 2.2.0 jar), so it runs only under `@EnableScheduling`. `DefaultsTest.withoutEnableSchedulingStalenessNeverMarksAHangingListenerFailed`: no job, Moments off, no `ScheduledAnnotationBeanPostProcessor`, and the hanging publication stays `PROCESSING` for 5 s. `ResubmitTest.modulithMomentsAlsoSwitchSchedulingOn`: with Moments on (the default with `spring-modulith-starter-jdbc`), scheduling is on even without the job's annotation.

`.published` was not exercised: the listener starts at once here. It applies to a publication whose listener never starts.

### 2. Resubmit: works

`ResubmitTest.aFailedPublicationIsHandledOnceTheListenerWorksAgain`: the listener throws, the publication is `FAILED`; the listener is switched to succeed, and the next job run completes it: `status=COMPLETED, completion_attempts=2`, one effect row.

### 3. Abandon: works without `applyAbandonPolicy()`, one call later than N

- `ResubmitTest.aThrowingListenerIsAbandonedWithoutApplyAbandonPolicy`, with N = 3: abandoned after **4** listener calls, `completion_attempts=4`, and never called again. The column starts at 1 and each resubmission adds 1 in the database, but the abandon check after a failed call reads the count the publication had when it was loaded, before that increment (`DefaultEventPublicationRegistry.markFailedOrAbandoned`, read in the jar). With N = 1 the first failure abandons it (`DefaultsTest.inDeleteModeAnAbandonedPublicationIsDeletedAndNotFound`).
- **Staleness failures count as attempts, but never abandon.** Every resubmission adds 1, whatever made the publication fail. The staleness check marks it failed directly, without the abandon check.
- **`findAll()`** returns the abandoned publication: same id, status `ABANDONED`.

### 4. Hanging listener: loops; `applyAbandonPolicy()` first stops it

- `ResubmitTest.aHangingListenerIsSentAgainAndAgainAndNeverAbandoned`: `completion_attempts=6`, 6 calls, all still hanging, never abandoned, with N = 3.
- `AbandonPolicyInJobTest.applyAbandonPolicyStopsTheHangingLoop`: the job calls `applyAbandonPolicy()`, then `resubmit(...)`. Abandoned at `completion_attempts=3` after 3 calls, with no call after that. `applyAbandonPolicy()` reads the stored count, so here N means N calls.
- **The order matters.** `applyAbandonPolicy()` looks only at `FAILED` publications, and `resubmit(...)` moves every eligible one to `RESUBMITTED`; called after `resubmit`, the policy finds none. **Manual try**, 2026-12-08: with the two calls swapped in `ResubmitJob`, `AbandonPolicyInJobTest` times out after 30 s without an abandon; a swapped job cannot stay in CI next to the right one.

### 5. Completion mode `update`: an abandoned publication stays, marked

All tests except `DefaultsTest` use `update`. An abandoned row keeps its attempts and gets `status=ABANDONED` and a `completion_date` (the time it was abandoned): `{status=ABANDONED, completion_attempts=4, completion_date=2026-12-08 09:12:55.318947}`. A failed row has `completion_date` null.

With the default, `delete`, an abandoned publication is deleted like a completed one, and `findAll()` returns nothing (`DefaultsTest.inDeleteModeAnAbandonedPublicationIsDeletedAndNotFound`).

## Times for the SPEC, and why

| Setting | Proposal | Why |
|---|---|---|
| `staleness.processing` | 5m | Longer than the slowest normal listener run. Too short, and a slow but working listener is failed and sent again while it still runs. |
| `staleness.published`, `.resubmitted` | 5m | Time a call may wait for a free executor thread. |
| `staleness.check-interval` | 1m | Adds at most one interval to the times above. |
| job interval | 1m | Retries come once per run: there is no back-off. |
| job `min-age` | 1m | Counts from the first publication, not the last failure (read in the jar), so it only keeps a fresh publication out. |
| `abandon-after-attempts` | 3 | 4 calls for a throwing listener, 3 for a hanging one (see 3 and 4). |
| `completion-mode` | `update` | `delete` removes abandoned publications, so nobody sees them. |

The job calls `applyAbandonPolicy()` before `resubmit(...)`, and the application has its own `@EnableScheduling`.

## Surprises

- **Abandon comes one call after N** for a throwing listener, but at N for one abandoned by `applyAbandonPolicy()` (see 3).
- **Moments switch scheduling on**, so the staleness check works by accident until Moments are turned off (see 1).
- **`delete` mode deletes abandoned publications** (see 5).
- **`resubmit` then `applyAbandonPolicy` never abandons a hanging listener**; the reverse order does (see 4).
