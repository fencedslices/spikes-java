package example.list;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.core.TargetEventPublication;

final class TestSupport {

    /** The board copier's listener id: the same text as NoteCopier.ID, which is not visible outside its package. */
    static final String COPIER = "board.note-copier";

    private TestSupport() {
    }

    /** Status, attempts and date of the board copier's publication for the note's event with this version; empty if none. */
    static Map<String, Object> publication(JdbcTemplate jdbc, UUID noteId, long version) {
        return publication(jdbc, COPIER, noteId, version);
    }

    static Map<String, Object> publication(JdbcTemplate jdbc, String listenerId, UUID noteId, long version) {
        var rows = jdbc.queryForList("""
                SELECT status, completion_attempts, publication_date FROM event_publication
                WHERE listener_id = ? AND serialized_event LIKE ? AND serialized_event ~ ?""",
                listenerId, "%" + noteId + "%", "\"version\":" + version + "[,}]");
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    /** For a resubmit filter: the publication is the board copier's. The registry hands its own publication type in. */
    static boolean isCopierPublication(EventPublication publication) {
        return publication instanceof TargetEventPublication target && target.getTargetIdentifier().getValue().equals(COPIER);
    }

    /** Starts a transaction on the connection that blocks every write to the copy table until it ends; reads go on. */
    static Connection lockCopies(Connection connection) throws SQLException {
        connection.setAutoCommit(false);
        connection.createStatement().execute("LOCK TABLE note_copy IN SHARE ROW EXCLUSIVE MODE");
        return connection;
    }

    static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
