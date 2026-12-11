package example.list;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.list.board.Board;
import example.list.notes.Notes;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;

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

    @Test
    void rightAfterTheWriteTheOwnListHasItAndTheCopyMayNot() throws Exception {
        try (var hold = holdCopies()) {
            var note = notes.add("held back");

            assertThat(notes.list()).contains(note);
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(2)).until(() -> !board.has(note.id()));
            hold.commit();
            await().atMost(Duration.ofSeconds(5)).until(() -> board.has(note.id()));
        }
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

        IntStream.range(0, 500).forEach(i -> notes.add("burst " + i));
        var lastWritten = System.nanoTime();
        var copiedRightAfter = burstCopies();
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(1)).until(() -> burstCopies() == 500);
        System.out.printf("copy lag, 500 writes in a row: missing right after the last write %d; all copied %d ms after it%n",
                500 - copiedRightAfter, (System.nanoTime() - lastWritten) / 1_000_000);
    }

    @Test
    void theLastKeyCopiedDoesNotMeanTheEarlierOnesAreAndThePublicationTableTellsWhen() {
        jdbc.execute("ALTER TABLE note_copy ADD CONSTRAINT fails_held CHECK (text <> 'held')");
        var first = notes.add("held");
        var later = IntStream.range(0, 4).mapToObj(i -> notes.add("later " + i)).toList();
        var last = later.getLast();
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(first.id()))
                && later.stream().allMatch(note -> board.has(note.id())));

        assertThat(board.has(last.id())).isTrue();
        assertThat(board.has(first.id())).isFalse();
        assertThat(board.caughtUpTo(last.savedAt())).isFalse();

        jdbc.execute("ALTER TABLE note_copy DROP CONSTRAINT fails_held");
        failed.resubmit(ResubmissionOptions.defaults());
        await().atMost(Duration.ofSeconds(5)).until(() -> board.caughtUpTo(last.savedAt()));
        assertThat(board.has(first.id())).isTrue();
        assertThat(board.list()).extracting(copy -> copy.id())
                .containsSubsequence(first.id(), later.get(0).id(), later.get(1).id(), later.get(2).id(), last.id());
    }

    /** A transaction that blocks every insert into the copy table until it ends; reads go on. */
    private Connection holdCopies() throws Exception {
        var connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        connection.createStatement().execute("LOCK TABLE note_copy IN SHARE ROW EXCLUSIVE MODE");
        return connection;
    }

    private int burstCopies() {
        return jdbc.queryForObject("SELECT count(*) FROM note_copy WHERE text LIKE 'burst %'", Integer.class);
    }

    private String status(UUID noteId) {
        var statuses = jdbc.queryForList("SELECT status FROM event_publication WHERE serialized_event LIKE ?",
                String.class, "%" + noteId + "%");
        return statuses.isEmpty() ? null : statuses.getFirst();
    }
}
