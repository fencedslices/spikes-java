package example.retention;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** Times the purge over many rows; prints the times and asserts only the rows left. */
@TestPropertySource(properties = "events.retention.purge.cron=-")
class PurgeVolumeTest extends RetentionTestSupport {

    private static final int ROWS = 10_000;
    private static final String BILLING = "example.retention.billing.BillingListener.on(example.retention.ordering.OrderPlaced)";
    private static final String MAILING = "example.retention.mailing.MailingListener.on(example.retention.ordering.OrderPlaced)";

    @Autowired
    EventPublicationsPurge purge;

    @Test
    void purgeOverTenThousandKeptAndTenThousandExpiredRows() {
        insertCompleted(BILLING);
        insertCompleted(MAILING);

        var deleting = time(purge::purge);
        var keepingOnly = time(purge::purge);

        System.out.printf("purge over %d kept and %d expired rows: %d ms; over the %d kept rows alone: %d ms%n",
                ROWS, ROWS, deleting, ROWS, keepingOnly);
        assertThat(rowsOf(BILLING)).isEqualTo(ROWS);
        assertThat(rowsOf(MAILING)).isZero();
    }

    private void insertCompleted(String listenerId) {
        jdbc.update("""
                INSERT INTO event_publication (id, listener_id, event_type, serialized_event, publication_date,
                        completion_date, status, completion_attempts, last_resubmission_date)
                SELECT gen_random_uuid(), ?, 'example.retention.ordering.OrderPlaced',
                        '{"orderId":"' || gen_random_uuid() || '"}', now() - INTERVAL '1 hour',
                        now() - INTERVAL '1 hour', 'COMPLETED', 1, now() - INTERVAL '1 hour'
                FROM generate_series(1, ?)""", listenerId, ROWS);
    }

    private int rowsOf(String listenerId) {
        return jdbc.queryForObject("SELECT count(*) FROM event_publication WHERE listener_id = ?", Integer.class, listenerId);
    }

    private static long time(Runnable action) {
        var start = System.nanoTime();
        action.run();
        return (System.nanoTime() - start) / 1_000_000;
    }
}
