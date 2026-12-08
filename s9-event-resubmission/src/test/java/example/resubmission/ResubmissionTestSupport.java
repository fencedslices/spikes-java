package example.resubmission;

import example.database.TestDatabase;
import example.resubmission.ListenerBehaviour.Mode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.AbandonedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.support.TransactionTemplate;

/** One application and one PostgreSQL per test class; the listener's behaviour is set per event. */
@SpringBootTest
@Import(TestDatabase.class)
@DirtiesContext
abstract class ResubmissionTestSupport {

    @Autowired
    ListenerBehaviour behaviour;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    AbandonedEventPublications abandoned;

    @Autowired
    ApplicationContext context;

    @AfterEach
    void releaseHangs() {
        behaviour.releaseHangs();
    }

    UUID publish(Mode mode) {
        var id = UUID.randomUUID();
        behaviour.set(id, mode);
        transactions.executeWithoutResult(status -> events.publishEvent(new WorkRequested(id)));
        return id;
    }

    /** The event's row in event_publication: all columns; empty if there is none. */
    Map<String, Object> row(UUID id) {
        var rows = jdbc.queryForList(
                "SELECT * FROM event_publication WHERE serialized_event LIKE ?",
                "%" + id + "%");
        return rows.isEmpty() ? Map.of() : rows.getFirst();
    }

    String status(UUID id) {
        return (String) row(id).get("status");
    }

    int attempts(UUID id) {
        return (Integer) row(id).get("completion_attempts");
    }

    /** What AbandonedEventPublications.findAll() returns for this event only. */
    List<? extends EventPublication> abandonedOf(UUID id) {
        var publicationId = row(id).get("id");
        return abandoned.findAll().stream().filter(publication -> publication.getIdentifier().equals(publicationId)).toList();
    }
}
