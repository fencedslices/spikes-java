package example.list;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.list.board.Board;
import example.list.board.NoteCopy;
import example.list.notes.Notes;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The copy under events sent again: after a restart, twice at once, and out of order. */
class RedeliveryTest {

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
    void anOlderVersionSentAgainAfterANewerOneLeavesTheNewerCopy() {
        try (var app = start()) {
            var jdbc = app.getBean(JdbcTemplate.class);
            var notes = app.getBean(Notes.class);
            jdbc.execute("ALTER TABLE note_copy ADD CONSTRAINT fails_held CHECK (text <> 'old')");
            var original = notes.add("old");
            await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(publication(jdbc, original.id(), 0).get("status")));
            var edited = notes.edit(original.id(), "edited");
            await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(publication(jdbc, original.id(), 1).get("status")));

            jdbc.execute("ALTER TABLE note_copy DROP CONSTRAINT fails_held");
            app.getBean(FailedEventPublications.class).resubmit(ResubmissionOptions.defaults());
            await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(publication(jdbc, original.id(), 0).get("status")));

            assertThat(app.getBean(Board.class).list()).filteredOn(copy -> copy.id().equals(original.id()))
                    .containsExactly(new NoteCopy(original.id(), "edited", edited.createdAt(), 1));
        }
    }

    @Test
    void anUnfinishedEventSentTwiceAtOnceAfterARestartLeavesOneCopy() throws Exception {
        UUID id;
        try (var first = start()) {
            var jdbc = first.getBean(JdbcTemplate.class);
            jdbc.execute("ALTER TABLE note_copy ADD CONSTRAINT fails_held CHECK (text <> 'restart')");
            id = first.getBean(Notes.class).add("restart").id();
            await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(publication(jdbc, id, 0).get("status")));
        }

        try (var second = start();
                var hold = DriverManager.getConnection(database.getJdbcUrl(), database.getUsername(), database.getPassword())) {
            var jdbc = second.getBean(JdbcTemplate.class);
            var failed = second.getBean(FailedEventPublications.class);
            jdbc.execute("ALTER TABLE note_copy DROP CONSTRAINT fails_held");
            hold.setAutoCommit(false);
            hold.createStatement().execute("LOCK TABLE note_copy IN SHARE ROW EXCLUSIVE MODE");

            // One resend reads the failed publication, then waits before it claims it, as in s9-event-resubmission.
            var read = new CountDownLatch(1);
            var go = new CountDownLatch(1);
            var olderList = CompletableFuture.runAsync(() -> failed.resubmit(ResubmissionOptions.defaults().withFilter(publication -> {
                read.countDown();
                await().atMost(Duration.ofSeconds(20)).until(() -> go.getCount() == 0);
                return true;
            })));
            assertThat(read.await(5, TimeUnit.SECONDS)).isTrue();
            failed.resubmit(ResubmissionOptions.defaults());
            await().atMost(Duration.ofSeconds(5)).until(() -> waitingCopies(jdbc) == 1);
            go.countDown();
            olderList.get(10, TimeUnit.SECONDS);
            await().atMost(Duration.ofSeconds(5)).until(() -> waitingCopies(jdbc) == 2);

            hold.commit();
            await().atMost(Duration.ofSeconds(5)).until(() -> waitingCopies(jdbc) == 0
                    && "COMPLETED".equals(publication(jdbc, id, 0).get("status")));
            System.out.println("sent twice after a restart: " + publication(jdbc, id, 0));
            assertThat(second.getBean(Board.class).list()).filteredOn(copy -> copy.id().equals(id))
                    .extracting(NoteCopy::text).containsExactly("restart");
        }
    }

    private static ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(ListApplication.class)
                .properties("spring.datasource.url=" + database.getJdbcUrl(),
                        "spring.datasource.username=" + database.getUsername(),
                        "spring.datasource.password=" + database.getPassword())
                .run();
    }

    /** The publication of the note's event with this version. */
    private static Map<String, Object> publication(JdbcTemplate jdbc, UUID noteId, long version) {
        var rows = jdbc.queryForList("SELECT status, completion_attempts FROM event_publication WHERE serialized_event LIKE ? AND serialized_event LIKE ?",
                "%" + noteId + "%", "%\"version\":" + version + "%");
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    /** Copy writes that wait for the table lock: each is one listener call in progress. */
    private static int waitingCopies(JdbcTemplate jdbc) {
        return jdbc.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND query LIKE 'INSERT INTO note_copy%'",
                Integer.class);
    }
}
