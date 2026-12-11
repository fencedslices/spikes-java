package example.list.board;

import example.list.notes.NoteSaved;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class NoteCopier {

    private final NoteCopyRepository copies;

    NoteCopier(NoteCopyRepository copies) {
        this.copies = copies;
    }

    @ApplicationModuleListener
    void on(NoteSaved event) {
        copies.upsert(event.id(), event.text(), event.createdAt(), event.version());
    }
}
