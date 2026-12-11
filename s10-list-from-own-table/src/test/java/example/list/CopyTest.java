package example.list;

import static example.list.TestSupport.lockCopies;
import static example.list.TestSupport.publication;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.list.board.Board;
import example.list.board.NoteCopy;
import example.list.notes.Notes;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.transaction.support.TransactionTemplate;

/** The board slice keeps a copy of the notes from their events. */
@SpringBootTest
@Import(TestDatabase.class)
class CopyTest {

    @Autowired
    Notes notes;

    @Autowired
    Board board;

    @Autowired
    FailedEventPublications failed;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DataSource dataSource;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    Clock clock;

    /** The context is shared with other test classes: their copies finish first. */
    @BeforeEach
    void copiesOfEarlierTestsAreDone() {
        var now = clock.instant();
        await().atMost(Duration.ofSeconds(10)).until(() -> board.caughtUpTo(now));
    }

    @Test
    void rightAfterTheWriteTheOwnListHasItAndTheCopyMayNot() throws Exception {
        try (var hold = lockCopies(dataSource.getConnection())) {
            var note = notes.add("held back");
            var written = clock.instant();

            assertThat(notes.list()).contains(note);
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(2)).until(() -> !board.has(note.id(), 0));
            assertThat(board.caughtUpTo(written)).isFalse();
            var published = ((Timestamp) publication(jdbc, note.id(), 0).get("publication_date")).toInstant();
            assertThat(board.caughtUpTo(published)).isFalse();
            hold.commit();
            await().atMost(Duration.ofSeconds(5)).until(() -> board.caughtUpTo(written));
            assertThat(board.has(note.id(), 0)).isTrue();
        }
    }

    @Test
    void aScreenThatWaitsForAnEditAsksForTheKeyAndTheVersion() throws Exception {
        var note = notes.add("before the edit");
        await().atMost(Duration.ofSeconds(5)).until(() -> board.has(note.id(), 0));

        try (var hold = lockCopies(dataSource.getConnection())) {
            var edited = notes.edit(note.id(), "after the edit");
            assertThat(edited.version()).isEqualTo(1);
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(2))
                    .until(() -> board.has(note.id(), 0) && !board.has(note.id(), 1));
            hold.commit();
        }
        await().atMost(Duration.ofSeconds(5)).until(() -> board.has(note.id(), 1));
        assertThat(board.list()).contains(new NoteCopy(note.id(), "after the edit", note.createdAt(), 1));
    }

    @Test
    void caughtUpToDoesNotWaitForAnEarlierNoteThatIsNotCommittedYet() throws Exception {
        var written = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        // Another request saves first and commits last.
        var other = CompletableFuture.supplyAsync(() -> transactions.execute(status -> {
            try {
                return notes.add("still open");
            } finally {
                written.countDown();
                TestSupport.awaitQuietly(commit);
            }
        }));
        written.await();
        Instant ownCreatedAt;
        try {
            var own = notes.add("own");
            var ownWritten = clock.instant();
            ownCreatedAt = own.createdAt();
            await().atMost(Duration.ofSeconds(5)).until(() -> board.has(own.id(), 0));

            assertThat(board.caughtUpTo(ownWritten)).isTrue();
            assertThat(board.list()).extracting(NoteCopy::text).doesNotContain("still open");
        } finally {
            commit.countDown();
        }
        var held = other.get();
        assertThat(held.createdAt()).isBefore(ownCreatedAt);
        await().atMost(Duration.ofSeconds(5)).until(() -> board.has(held.id(), 0));
    }

    @Test
    void anotherListenersFailedPublicationDoesNotHoldTheBoardBack() {
        var note = notes.add(FailingListener.MARKER);
        var written = clock.instant();
        await().atMost(Duration.ofSeconds(5)).until(() -> board.has(note.id(), 0)
                && "FAILED".equals(publication(jdbc, FailingListener.ID, note.id(), 0).get("status")));

        assertThat(board.caughtUpTo(written)).isTrue();
    }

    @Test
    void aScreenThatAsksForItsKeyUntilItIsThereSeesEveryWrite() {
        var lagsMicros = new ArrayList<Long>();
        var missingRightAfter = 0;
        for (var i = 0; i < 200; i++) {
            var note = notes.add("one at a time " + i);
            var written = System.nanoTime();
            if (!board.has(note.id(), 0)) {
                missingRightAfter++;
            }
            await().atMost(Duration.ofSeconds(5)).pollInterval(Duration.ofMillis(1)).until(() -> board.has(note.id(), 0));
            lagsMicros.add((System.nanoTime() - written) / 1000);
        }
        lagsMicros.sort(null);
        System.out.printf("copy lag, one write at a time, 200 writes: missing right after the write %d; min %d us, median %d us, p99 %d us, max %d us%n",
                missingRightAfter, lagsMicros.getFirst(), lagsMicros.get(100), lagsMicros.get(197), lagsMicros.getLast());
    }

    @Test
    void theLastKeyCopiedDoesNotMeanTheEarlierOnesAreAndThePublicationTableTellsWhen() {
        jdbc.execute("ALTER TABLE note_copy ADD CONSTRAINT fails_held CHECK (text <> 'held')");
        try {
            var beforeFirst = clock.instant();
            var first = notes.add("held");
            var later = IntStream.range(0, 4).mapToObj(i -> notes.add("later " + i)).toList();
            var afterLast = clock.instant();
            await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(publication(jdbc, first.id(), 0).get("status"))
                    && later.stream().allMatch(note -> board.has(note.id(), 0)));

            assertThat(board.has(later.getLast().id(), 0)).isTrue();
            assertThat(board.has(first.id(), 0)).isFalse();
            assertThat(board.caughtUpTo(afterLast)).isFalse();
            assertThat(board.caughtUpTo(beforeFirst)).isTrue();

            jdbc.execute("ALTER TABLE note_copy DROP CONSTRAINT fails_held");
            failed.resubmit(ResubmissionOptions.defaults());
            await().atMost(Duration.ofSeconds(5)).until(() -> board.caughtUpTo(afterLast));
            assertThat(board.has(first.id(), 0)).isTrue();
        } finally {
            jdbc.execute("ALTER TABLE note_copy DROP CONSTRAINT IF EXISTS fails_held");
            failed.resubmit(ResubmissionOptions.defaults());
        }
    }
}
