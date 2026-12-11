package example.list;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import org.springframework.jdbc.core.JdbcTemplate;

final class TestSupport {

    private TestSupport() {
    }

    /** Status and attempts of the publication of the note's event with this version; empty if there is none. */
    static Map<String, Object> publication(JdbcTemplate jdbc, UUID noteId, long version) {
        var rows = jdbc.queryForList(
                "SELECT status, completion_attempts FROM event_publication WHERE serialized_event LIKE ? AND serialized_event LIKE ?",
                "%" + noteId + "%", "%\"version\":" + version + "%");
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
