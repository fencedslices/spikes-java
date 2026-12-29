package example.list.notes;

import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.ListCrudRepository;

interface NoteRepository extends ListCrudRepository<Note, UUID> {

    List<Note> findAllByOrderByCreatedAt();
}
