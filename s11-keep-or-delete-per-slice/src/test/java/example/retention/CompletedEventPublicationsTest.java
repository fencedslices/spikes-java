package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.events.core.TargetEventPublication;
import org.springframework.test.context.TestPropertySource;

/** Mode update, no purge job; a throwing listener is abandoned at its first failure. */
@TestPropertySource(properties = {"events.retention.purge.enabled=false",
        "spring.modulith.events.resubmission.abandon-after-attempts=1"})
class CompletedEventPublicationsTest extends RetentionTestSupport {

    @Test
    void deletePublicationsOlderThanRemovesOnlyOldCompletedRows() {
        var old = publish("mailing");
        var fresh = publish();
        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", old))
                && "ABANDONED".equals(status("mailing", old)) && "COMPLETED".equals(status("billing", fresh)));
        completedAgo(MAIN, "billing", old, Duration.ofHours(2));
        completedAgo(MAIN, "mailing", old, Duration.ofHours(2));

        completed.deletePublicationsOlderThan(Duration.ofHours(1));

        assertThat(exists(MAIN, "billing", old)).isFalse();
        assertThat(status("mailing", old)).isEqualTo("ABANDONED");
        assertThat(status("billing", fresh)).isEqualTo("COMPLETED");
    }

    @Test
    void deletePublicationsByPredicateRemovesOnlyMatchingCompletedRows() {
        var id = publish();
        var abandoned = publish("billing");
        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", id))
                && "COMPLETED".equals(status("mailing", id)) && "ABANDONED".equals(status("billing", abandoned)));

        completed.deletePublications(publication -> ((TargetEventPublication) publication)
                .getTargetIdentifier().getValue().startsWith("example.retention.billing."));

        assertThat(exists(MAIN, "billing", id)).isFalse();
        assertThat(status("mailing", id)).isEqualTo("COMPLETED");
        assertThat(status("billing", abandoned)).isEqualTo("ABANDONED");
    }
}
