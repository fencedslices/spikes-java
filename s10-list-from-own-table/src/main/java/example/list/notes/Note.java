package example.list.notes;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

/** A note in the notes slice's own table. The database makes the id; Spring Data JDBC counts the version. */
public record Note(@Id UUID id, String text, Instant createdAt, Instant savedAt, @Version Long version) {

    Note withText(String newText) {
        return new Note(id, newText, createdAt, Instant.now(), version);
    }
}
