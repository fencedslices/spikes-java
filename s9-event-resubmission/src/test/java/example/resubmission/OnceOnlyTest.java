package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The listener's effect, one row per event, under double delivery, restarts and two instances. */
class OnceOnlyTest {

    static final PostgreSQLContainer database = new PostgreSQLContainer("postgres:18-alpine");

    @BeforeAll
    static void startDatabase() {
        database.start();
    }

    @AfterAll
    static void stopDatabase() {
        database.stop();
    }

    @Test
    void withCompletionInTheListenerTheEffectAndTheCompletionCommitTogether() {
        try (var instance = Instance.start(database)) {
            var id = instance.publish(Mode.HOLD_AFTER_COMMIT);

            await().atMost(Duration.ofSeconds(2)).until(() -> instance.effects(id) == 1);
            assertThat(instance.status(id)).isEqualTo("COMPLETED");
            await().during(Duration.ofSeconds(4)).atMost(Duration.ofSeconds(5))
                    .until(() -> instance.behaviour().calls(id) == 1);
        }
    }

    @Test
    void withCompletionAfterTheListenerADeliveryBetweenCommitAndCompletionIsAbsorbed() {
        try (var instance = Instance.start(database, "spring.modulith.events.completion=in-interceptor")) {
            var id = instance.publish(Mode.HOLD_AFTER_COMMIT);

            await().atMost(Duration.ofSeconds(2)).until(() -> instance.effects(id) == 1);
            assertThat(instance.status(id)).isEqualTo("PROCESSING");
            await().atMost(Duration.ofSeconds(10)).until(() -> "COMPLETED".equals(instance.status(id)));
            instance.behaviour().releaseHangs();
            await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                    .until(() -> "COMPLETED".equals(instance.status(id)));
            report("in-interceptor, held after commit", instance, id);
            assertThat(instance.behaviour().calls(id)).isEqualTo(2);
            assertThat(instance.behaviour().duplicates(id)).isEqualTo(1);
            assertThat(instance.effects(id)).isEqualTo(1);
        }
    }

    @Test
    void aHangingListenerAndItsSecondCopyBothFinishWithOneEffect() {
        try (var instance = Instance.start(database)) {
            var id = instance.publish(Mode.HANG);

            await().atMost(Duration.ofSeconds(10)).until(() -> instance.behaviour().calls(id) == 2);
            instance.behaviour().releaseHangs();
            await().atMost(Duration.ofSeconds(5)).until(() -> instance.behaviour().duplicates(id) == 1);
            await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(instance.status(id)));
            report("hanging, two copies released", instance, id);
            assertThat(instance.effects(id)).isEqualTo(1);
        }
    }

    @Test
    void aPublicationLeftInProcessingByAStoppedApplicationIsSentAgainAfterARestart() {
        var first = Instance.start(database, "spring.lifecycle.timeout-per-shutdown-phase=1s");
        var firstBehaviour = first.behaviour();
        var id = first.publish(Mode.HANG);
        await().atMost(Duration.ofSeconds(2)).until(() -> "PROCESSING".equals(first.status(id)));
        first.context().close(); // without releasing the hang, as when a process dies with a call stuck
        assertThat(jdbc().queryForObject("SELECT status FROM event_publication WHERE serialized_event LIKE ?",
                String.class, "%" + id + "%")).isEqualTo("PROCESSING");

        try (var second = Instance.start(database)) {
            await().atMost(Duration.ofSeconds(10)).until(() -> "COMPLETED".equals(second.status(id)));
            report("restarted", second, id);
            assertThat(second.behaviour().calls(id)).isEqualTo(1);
            assertThat(second.effects(id)).isEqualTo(1);
        } finally {
            firstBehaviour.releaseHangs();
        }
    }

    @Test
    void twoInstancesMaySendAPublicationTwiceAndTheKeyAbsorbsIt() {
        var events = 50;
        try (var a = Instance.start(database, "resubmission.job.interval=100ms");
                var b = Instance.start(database, "resubmission.job.interval=100ms")) {
            var ids = IntStream.range(0, events).mapToObj(i -> a.publish(Mode.THROW)).toList();
            await().atMost(Duration.ofSeconds(5)).until(() -> ids.stream().allMatch(id -> "FAILED".equals(a.status(id))));
            ids.forEach(id -> a.behaviour().set(id, Mode.SUCCEED));

            await().atMost(Duration.ofSeconds(20)).until(() -> ids.stream().allMatch(id -> "COMPLETED".equals(a.status(id))));
            var resent = ids.stream().mapToInt(id -> a.behaviour().calls(id) - 1 + b.behaviour().calls(id)).toArray();
            var byA = ids.stream().mapToInt(id -> a.behaviour().calls(id) - 1).sum();
            var byB = ids.stream().mapToInt(id -> b.behaviour().calls(id)).sum();
            var duplicates = ids.stream().mapToInt(id -> a.behaviour().duplicates(id) + b.behaviour().duplicates(id)).sum();
            System.out.println("two instances: " + events + " failed publications, re-sent by a " + byA + ", by b " + byB
                    + ", sent more than once " + IntStream.of(resent).filter(n -> n > 1).count() + ", duplicates absorbed " + duplicates);
            assertThat(byA).isPositive();
            assertThat(byB).isPositive();
            assertThat(IntStream.of(resent).min().orElseThrow()).isEqualTo(1);
            assertThat(IntStream.of(resent).map(n -> n - 1).sum()).isEqualTo(duplicates);
            assertThat(ids).allSatisfy(id -> assertThat(a.effects(id)).isEqualTo(1));
        }
    }

    @Test
    void anInstanceWorkingFromAnOlderListSendsAPublicationTheOtherHasStarted() throws Exception {
        try (var a = Instance.start(database, "resubmission.job.min-age=3s");
                var b = Instance.start(database, "resubmission.job.enabled=false")) {
            var id = a.publish(Mode.THROW);
            await().atMost(Duration.ofSeconds(2)).until(() -> "FAILED".equals(a.status(id)));
            a.behaviour().set(id, Mode.HANG);

            // b reads the failed publication, then waits in the filter, before it claims it
            var read = new CountDownLatch(1);
            var go = new CountDownLatch(1);
            var bResubmits = CompletableFuture.runAsync(() -> b.context().getBean(FailedEventPublications.class)
                    .resubmit(ResubmissionOptions.defaults().withFilter(publication -> {
                        read.countDown();
                        await().atMost(Duration.ofSeconds(20)).until(() -> go.getCount() == 0);
                        return true;
                    })));
            assertThat(read.await(5, TimeUnit.SECONDS)).isTrue();
            await().atMost(Duration.ofSeconds(10)).until(() -> a.behaviour().calls(id) == 2 && "PROCESSING".equals(a.status(id)));
            go.countDown();
            bResubmits.get();

            await().atMost(Duration.ofSeconds(5)).until(() -> b.behaviour().calls(id) == 1 && a.effects(id) == 1);
            a.behaviour().releaseHangs();
            await().atMost(Duration.ofSeconds(5)).until(() -> a.behaviour().duplicates(id) == 1);
            report("older list", a, id);
            assertThat(a.behaviour().calls(id) - 1 + b.behaviour().calls(id)).isEqualTo(2);
            assertThat(a.effects(id)).isEqualTo(1);
        }
    }

    @Test
    void aReSentListenerSlowerThanProcessingGetsASecondCopy() {
        assertThat(callsAndDuplicatesOfASlowReSentListener("spring.modulith.events.staleness.processing=2s",
                "spring.modulith.events.staleness.resubmitted=10s")).containsExactly(3, 1);
    }

    @Test
    void aReSentListenerFasterThanProcessingRunsOnceWhateverResubmittedIs() {
        assertThat(callsAndDuplicatesOfASlowReSentListener("spring.modulith.events.staleness.processing=10s",
                "spring.modulith.events.staleness.resubmitted=1s")).containsExactly(2, 0);
    }

    @Test
    void processingCountsFromThePublicationSoWaitingForAThreadUsesItUp() {
        try (var instance = Instance.start(database, "spring.task.execution.pool.core-size=1",
                "spring.modulith.events.staleness.published=20s", "spring.modulith.events.staleness.processing=5s")) {
            var first = instance.publish(Mode.HANG);
            await().atMost(Duration.ofSeconds(2)).until(() -> "PROCESSING".equals(instance.status(first)));
            var queued = instance.publish(Mode.HANG);
            await().pollDelay(Duration.ofSeconds(4)).until(() -> true);
            assertThat(instance.behaviour().calls(queued)).isZero();

            instance.behaviour().set(first, Mode.SUCCEED);
            await().atMost(Duration.ofSeconds(2)).until(() -> instance.behaviour().calls(queued) == 1);
            var started = Instant.now();
            await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(instance.status(queued)));
            var failedAfter = Duration.between(started, Instant.now());
            System.out.println("queued 4 s for the only thread: FAILED " + failedAfter.toMillis() + " ms after its call began");
            assertThat(failedAfter).isLessThan(Duration.ofSeconds(5));
            assertThat(instance.behaviour().calls(queued)).isEqualTo(1);
        }
    }

    /** Fails the first call, then lets the re-sent call run for 4 s; returns all calls and the duplicates, with one effect. */
    private List<Integer> callsAndDuplicatesOfASlowReSentListener(String... staleness) {
        try (var instance = Instance.start(database, staleness)) {
            var id = instance.publish(Mode.THROW);
            await().atMost(Duration.ofSeconds(2)).until(() -> "FAILED".equals(instance.status(id)));
            instance.behaviour().set(id, Mode.HANG);
            await().atMost(Duration.ofSeconds(5)).until(() -> instance.behaviour().calls(id) == 2);

            await().pollDelay(Duration.ofSeconds(4)).until(() -> true);
            instance.behaviour().releaseHangs();
            await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(instance.status(id)));
            report("re-sent call of 4 s with " + String.join(", ", staleness), instance, id);
            assertThat(instance.effects(id)).isEqualTo(1);
            return List.of(instance.behaviour().calls(id), instance.behaviour().duplicates(id));
        }
    }

    private static JdbcTemplate jdbc() {
        return new JdbcTemplate(new DriverManagerDataSource(database.getJdbcUrl(), database.getUsername(), database.getPassword()));
    }

    private static void report(String label, Instance instance, UUID id) {
        System.out.println(label + ": status " + instance.status(id) + ", calls " + instance.behaviour().calls(id)
                + ", duplicates " + instance.behaviour().duplicates(id) + ", effects " + instance.effects(id));
    }
}
