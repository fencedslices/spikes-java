package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {"spring.modulith.events.completion-mode=archive", "events.retention.purge.cron=-"})
class ArchiveModeTest extends RetentionTestSupport {

    @Test
    void aCompletedPublicationMovesToTheArchiveTable() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5)).until(() -> exists(ARCHIVE, "billing", id) && !exists(MAIN, "billing", id));
        var archived = row(ARCHIVE, "billing", id);
        assertThat(archived.get("status")).isEqualTo("COMPLETED");
        assertThat(archived.get("completion_date")).isNotNull();
        assertThat(completed.findAll()).anySatisfy(publication -> assertThat(publication.getIdentifier()).isEqualTo(archived.get("id")));
    }

    @Test
    void deletePublicationsByPredicateLeavesArchivedRows() {
        var id = publish();
        await().atMost(Duration.ofSeconds(5)).until(() -> exists(ARCHIVE, "billing", id));

        completed.deletePublications(publication -> true);

        // The predicate's matches are read from the archive table, but deleted from the main table.
        assertThat(exists(ARCHIVE, "billing", id)).isTrue();
    }
}
