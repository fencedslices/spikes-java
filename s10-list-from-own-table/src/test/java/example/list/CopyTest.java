package example.list;

import static org.assertj.core.api.Assertions.assertThat;
import static example.list.TestSupport.publication;
import static org.awaitility.Awaitility.await;

import example.list.board.Board;
import example.list.board.NoteCopy;
import example.list.notes.Notes;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;
import javax.sql.DataSource;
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

    @Test
    void rightAfterTheWriteTheOwnListHasItAndTheCopyMayNot() throws Exception {
        try (var hold = holdCopies()) {
            var note = notes.add("held back");

            assertThat(notes.list()).contains(note);
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(2)).until(() -> !board.has(note.id()));
            assertThat(board.caughtUpTo(note.savedAt())).isFalse();
            hold.commit();
            await().atMost(Duration.ofSeconds(5)).until(() -> board.caughtUpTo(note.savedAt()));
            assertThat(board.has(note.id())).isTrue();
        }
    }

    @Test
    void anEditOfANoteWhoseCopyExistsReplacesTheCopy() {
        var note = notes.add("before the edit");
        await().atMost(Duration.ofSeconds(5)).until(() -> board.has(note.id()));

        var edited = notes.edit(note.id(), "after the edit");
        assertThat(edited.version()).isEqualTo(1);
        await().atMost(Duration.ofSeconds(5)).until(() -> board.list().contains(new NoteCopy(note.id(), "after the edit", note.createdAt(), 1)));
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
        Instant ownSavedAt;
        try {
            var own = notes.add("own");
            ownSavedAt = own.savedAt();
            await().atMost(Duration.ofSeconds(5)).until(() -> board.has(own.id()));

            assertThat(board.caughtUpTo(own.savedAt())).isTrue();
            assertThat(board.list()).extracting(NoteCopy::text).doesNotContain("still open");
        } finally {
            commit.countDown();
        }
        var held = other.get();
        assertThat(held.savedAt()).isBefore(ownSavedAt);
        await().atMost(Duration.ofSeconds(5)).until(() -> board.has(held.id()));
    }

    @Test
    void aScreenThatAsksForItsKeyUntilItIsThereSeesEveryWrite() throws Exception {
        var lagsMicros = new ArrayList<Long>();
        var missingRightAfter = 0;
        for (var i = 0; i < 200; i++) {
            var note = notes.add("one at a time " + i);
            var written = System.nanoTime();
            if (!board.has(note.id())) {
                missingRightAfter++;
            }
            await().atMost(Duration.ofSeconds(5)).pollInterval(Duration.ofMillis(1)).until(() -> board.has(note.id()));
            lagsMicros.add((System.nanoTime() - written) / 1000);
        }
        lagsMicros.sort(null);
        System.out.printf("copy lag, one write at a time, 200 writes: missing right after the write %d; min %d us, median %d us, p99 %d us, max %d us%n",
                missingRightAfter, lagsMicros.getFirst(), lagsMicros.get(100), lagsMicros.get(197), lagsMicros.getLast());
    }

    @Test
    void theLastKeyCopiedDoesNotMeanTheEarlierOnesAreAndThePublicationTableTellsWhen() {
        jdbc.execute("ALTER TABLE note_copy ADD CONSTRAINT fails_held CHECK (text <> 'held')");
        var first = notes.add("held");
        var later = IntStream.range(0, 4).mapToObj(i -> notes.add("later " + i)).toList();
        var last = later.getLast();
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(publication(jdbc, first.id(), 0).get("status"))
                && later.stream().allMatch(note -> board.has(note.id())));

        assertThat(board.has(last.id())).isTrue();
        assertThat(board.has(first.id())).isFalse();
        assertThat(board.caughtUpTo(last.savedAt())).isFalse();
        assertThat(board.caughtUpTo(first.savedAt().minusNanos(1000))).isTrue();

        jdbc.execute("ALTER TABLE note_copy DROP CONSTRAINT fails_held");
        failed.resubmit(ResubmissionOptions.defaults());
        await().atMost(Duration.ofSeconds(5)).until(() -> board.caughtUpTo(last.savedAt()));
        assertThat(board.has(first.id())).isTrue();
    }

    /** A transaction that blocks every insert into the copy table until it ends; reads go on. */
    private Connection holdCopies() throws Exception {
        var connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        connection.createStatement().execute("LOCK TABLE note_copy IN SHARE ROW EXCLUSIVE MODE");
        return connection;
    }
}
