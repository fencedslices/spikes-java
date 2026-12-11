package example.list.board;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;

interface NoteCopyRepository extends ListCrudRepository<NoteCopy, UUID> {

    List<NoteCopy> findAllByOrderByCreatedAt();

    boolean existsByIdAndVersionGreaterThanEqual(UUID id, long version);

    /** Writes the copy by key. A delivery of the same or an older version changes nothing. */
    @Modifying
    @Query("""
            INSERT INTO note_copy (id, text, created_at, version) VALUES (:id, :text, :createdAt, :version)
            ON CONFLICT (id) DO UPDATE SET text = EXCLUDED.text, version = EXCLUDED.version
            WHERE note_copy.version < EXCLUDED.version""")
    int upsert(UUID id, String text, Instant createdAt, long version);
}
