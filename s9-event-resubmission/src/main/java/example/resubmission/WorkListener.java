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
    void on(WorkRequested event) throws InterruptedException {
        behaviour.apply(event.id());
        jdbc.update("INSERT INTO resubmission_effect (event_id) VALUES (?)", event.id());
    }
}
