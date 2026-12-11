package example.list;

import static org.assertj.core.api.Assertions.assertThat;

import example.list.notes.Note;
import example.list.notes.Notes;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;

/** The notes slice lists its own table. */
@SpringBootTest
@Import(TestDatabase.class)
class OwnTableTest {

    @Autowired
    Notes notes;

    @Autowired
    TransactionTemplate transactions;

    @Test
    void theListShowsEveryWriteRightAfterIt() {
        var before = notes.list().size();
        for (var i = 0; i < 300; i++) {
            var note = notes.add("note " + i);
            assertThat(notes.list()).hasSize(before + i + 1).contains(note);

            var edited = notes.edit(note.id(), "edited " + i);
            assertThat(notes.list()).contains(edited).doesNotContain(note);
        }
    }

    @Test
    void aReaderThatKeepsTheNewestTimeItSawMissesALateCommit() throws Exception {
        var start = Instant.now();
        var written = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        // Saved first, committed last: a slow request.
        var early = CompletableFuture.supplyAsync(() -> transactions.execute(status -> {
            var note = notes.add("early");
            written.countDown();
            awaitQuietly(commit);
            return note;
        }));
        written.await();
        var late = notes.add("late");

        var firstRead = since(start);
        assertThat(firstRead).extracting(Note::text).containsExactly("late");
        var newestSeen = firstRead.stream().map(Note::createdAt).max(Comparator.naturalOrder()).orElseThrow();
        commit.countDown();
        var earlyNote = early.get();

        assertThat(earlyNote.createdAt()).isBefore(late.createdAt());
        assertThat(since(newestSeen)).extracting(Note::id).doesNotContain(earlyNote.id());
        assertThat(notes.list()).extracting(Note::id).contains(earlyNote.id(), late.id());
    }

    /** What a reader that asks only for notes newer than the newest it has seen gets. */
    private List<Note> since(Instant newestSeen) {
        return notes.list().stream().filter(note -> note.createdAt().isAfter(newestSeen)).toList();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
