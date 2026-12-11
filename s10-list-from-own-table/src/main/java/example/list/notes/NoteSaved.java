package example.list.notes;

import java.time.Instant;
import java.util.UUID;

/** A note was added or changed. The version tells a copy which state is newer. */
public record NoteSaved(UUID id, String text, Instant createdAt, Instant savedAt, long version) {
}
