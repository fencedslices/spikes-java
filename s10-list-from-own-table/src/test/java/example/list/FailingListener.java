package example.list;

import example.list.notes.NoteSaved;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** A second listener of the notes' event, outside the board, that fails for one marker text. */
@Component
class FailingListener {

    static final String ID = "test.failing-listener";
    static final String MARKER = "fails in the other listener";

    @ApplicationModuleListener(id = ID)
    void on(NoteSaved event) {
        if (MARKER.equals(event.text())) {
            throw new IllegalStateException("Fails for " + event.id());
        }
    }
}
