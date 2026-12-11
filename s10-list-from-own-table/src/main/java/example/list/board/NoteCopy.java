package example.list.board;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;

/** The board slice's copy of a note. */
public record NoteCopy(@Id UUID id, String text, Instant createdAt, long version) {
}
