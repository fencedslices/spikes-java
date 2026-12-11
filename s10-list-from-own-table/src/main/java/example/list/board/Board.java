package example.list.board;

import example.list.notes.NoteSaved;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.modulith.events.core.EventPublicationRegistry;
import org.springframework.stereotype.Service;

/** Reads the board slice's copy. */
@Service
public class Board {

    private final NoteCopyRepository copies;
    private final EventPublicationRegistry publications;

    Board(NoteCopyRepository copies, EventPublicationRegistry publications) {
        this.copies = copies;
        this.publications = publications;
    }

    public List<NoteCopy> list() {
        return copies.findAllByOrderByCreatedAt();
    }

    public boolean has(UUID id) {
        return copies.existsById(id);
    }

    /** True when no note saved at or before this time still waits for its copy. */
    public boolean caughtUpTo(Instant savedAt) {
        return publications.findIncompletePublications().stream()
                .noneMatch(publication -> publication.getEvent() instanceof NoteSaved saved && !saved.savedAt().isAfter(savedAt));
    }
}
