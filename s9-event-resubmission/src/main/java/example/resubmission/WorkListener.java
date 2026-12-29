package example.resubmission;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class WorkListener {

    private final ListenerBehaviour behaviour;
    private final JdbcTemplate jdbc;

    WorkListener(ListenerBehaviour behaviour, JdbcTemplate jdbc) {
        this.behaviour = behaviour;
        this.jdbc = jdbc;
    }

    @ApplicationModuleListener
    void on(WorkRequested event) {
        behaviour.apply(event.id());
        // The constraint decides: a second delivery inserts nothing, and its transaction still commits.
        var inserted = jdbc.update("INSERT INTO resubmission_effect (event_id) VALUES (?) ON CONFLICT (event_id) DO NOTHING",
                event.id());
        behaviour.effectWritten(event.id(), inserted == 1);
    }
}
