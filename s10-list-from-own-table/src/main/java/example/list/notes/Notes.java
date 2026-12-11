package example.list.notes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Writes notes and lists them from the slice's own table. */
@Service
public class Notes {

    private final NoteRepository notes;
    private final ApplicationEventPublisher events;

    Notes(NoteRepository notes, ApplicationEventPublisher events) {
        this.notes = notes;
        this.events = events;
    }

    @Transactional
    public Note add(String text) {
        var now = Instant.now();
        return saved(notes.save(new Note(null, text, now, now, null)));
    }

    @Transactional
    public Note edit(UUID id, String text) {
        return saved(notes.save(notes.findById(id).orElseThrow().withText(text)));
    }

    @Transactional(readOnly = true)
    public List<Note> list() {
        return notes.findAllByOrderByCreatedAt();
    }

    private Note saved(Note note) {
        events.publishEvent(new NoteSaved(note.id(), note.text(), note.createdAt(), note.savedAt(), note.version()));
        return note;
    }
}
