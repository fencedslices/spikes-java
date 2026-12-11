package example.retention;

import example.retention.ordering.OrderPlaced;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.support.TransactionTemplate;

/** One application and one PostgreSQL per test class, with the settings of src/main/resources/application.yml. */
@SpringBootTest(properties = "events.retention.purge.cron=* * * * * *")
@Import(TestDatabase.class)
@DirtiesContext
abstract class RetentionTestSupport {

    static final String MAIN = "event_publication";
    static final String ARCHIVE = "event_publication_archive";

    @Autowired
    Deliveries deliveries;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    CompletedEventPublications completed;

    @Autowired
    FailedEventPublications failed;

    /** Publishes one event; the listeners of the named slices throw for it. */
    UUID publish(String... failingSlices) {
        var id = UUID.randomUUID();
        for (var slice : failingSlices) {
            deliveries.fail(slice, id);
        }
        transactions.executeWithoutResult(status -> events.publishEvent(new OrderPlaced(id)));
        return id;
    }

    /** The row of one slice's listener for one event in the given table; empty if there is none. */
    Map<String, Object> row(String table, String slice, UUID id) {
        var rows = jdbc.queryForList("SELECT * FROM " + table + " WHERE listener_id LIKE ? AND serialized_event LIKE ?",
                listenerOf(slice) + "%", "%" + id + "%");
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    /** The status of the row of the listener with this exact id for one event; null if there is none. */
    String statusOfListener(String listenerId, UUID id) {
        var statuses = jdbc.queryForList("SELECT status FROM " + MAIN + " WHERE listener_id = ? AND serialized_event LIKE ?",
                String.class, listenerId, "%" + id + "%");
        return statuses.isEmpty() ? null : statuses.getFirst();
    }

    /** The listener id prefix of a slice's listener: billing.invoices has example.retention.billing.invoices.InvoicesListener. */
    static String listenerOf(String slice) {
        var name = slice.substring(slice.lastIndexOf('.') + 1);
        return "example.retention." + slice + "." + Character.toUpperCase(name.charAt(0)) + name.substring(1) + "Listener.on(";
    }

    String status(String slice, UUID id) {
        return (String) row(MAIN, slice, id).get("status");
    }

    boolean exists(String table, String slice, UUID id) {
        return !row(table, slice, id).isEmpty();
    }

    /** Moves a completion date into the past, as if the row had been completed that long ago. */
    void completedAgo(String table, String slice, UUID id, Duration age) {
        jdbc.update("UPDATE " + table + " SET completion_date = completion_date - ? * INTERVAL '1 second' WHERE id = ?",
                age.toSeconds(), row(table, slice, id).get("id"));
    }

    /** The resubmission path without republish-on-restart: abandon policy first, then resubmit. */
    void resubmit() {
        failed.applyAbandonPolicy();
        failed.resubmit(ResubmissionOptions.defaults());
    }
}
