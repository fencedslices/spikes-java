package example.list.board;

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

    /** True when the copy has this note at this version or a newer one. A screen that waits for its write asks this. */
    public boolean has(UUID id, long version) {
        return copies.existsByIdAndVersionGreaterThanEqual(id, version);
    }

    /**
     * True when no event published at or before this time still waits for the board's copy. Meant for the caller's own
     * writes, already committed, with a time taken from the application's Clock after the last of them returned: a note
     * another request saved earlier but has not committed yet has no publication and is not waited for.
     */
    public boolean caughtUpTo(Instant time) {
        return publications.findIncompletePublications().stream()
                .filter(publication -> publication.getTargetIdentifier().getValue().equals(NoteCopier.ID))
                .noneMatch(publication -> !publication.getPublicationDate().isAfter(time));
    }
}
