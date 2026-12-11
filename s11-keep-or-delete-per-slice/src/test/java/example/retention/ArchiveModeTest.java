package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The purge refuses archive mode, so it is replaced by a mock here. */
@TestPropertySource(properties = {"spring.modulith.events.completion-mode=archive", "events.retention.purge.cron=-"})
class ArchiveModeTest extends RetentionTestSupport {

    @MockitoBean
    EventPublicationsPurge purge;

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

        var offered = new ArrayList<Object>();
        completed.deletePublications(publication -> offered.add(publication.getIdentifier()));

        assertThat(offered).contains(row(ARCHIVE, "billing", id).get("id"));

        // The predicate is offered the archived row and matches it; the row is still in the archive table afterwards.
        assertThat(exists(ARCHIVE, "billing", id)).isTrue();
    }
}
