package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** application.yml as shipped: billing keeps its completed publications for 30 days, mailing keeps none. */
class PerSliceRetentionTest extends RetentionTestSupport {

    @Test
    void billingKeepsItsCompletedPublicationAndMailingsIsRemoved() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5)).until(() -> deliveries.calls("mailing", id) == 1);
        await().atMost(Duration.ofSeconds(5)).until(() -> !exists(MAIN, "mailing", id));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> "COMPLETED".equals(status("billing", id)));
    }

    @Test
    void aKeptPublicationOlderThanItsRetentionIsPurgedAndNothingElse() {
        var old = publish("mailing");
        var fresh = publish();
        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", old))
                && "FAILED".equals(status("mailing", old)) && "COMPLETED".equals(status("billing", fresh)));

        completedAgo(MAIN, "billing", old, Duration.ofDays(31));

        await().atMost(Duration.ofSeconds(5)).until(() -> !exists(MAIN, "billing", old));
        assertThat(status("billing", fresh)).isEqualTo("COMPLETED");
        assertThat(status("mailing", old)).isEqualTo("FAILED");
    }

    @Test
    void anUnfinishedPublicationSurvivesThePurgeAndIsResentWhileTheKeptOneIsNot() {
        var id = publish("mailing");
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status("mailing", id))
                && "COMPLETED".equals(status("billing", id)));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> "FAILED".equals(status("mailing", id)));

        deliveries.succeed("mailing", id);
        resubmit();

        await().atMost(Duration.ofSeconds(5)).until(() -> !exists(MAIN, "mailing", id));
        assertThat(deliveries.calls("mailing", id)).isEqualTo(2);
        assertThat(deliveries.calls("billing", id)).isEqualTo(1);
        assertThat(status("billing", id)).isEqualTo("COMPLETED");
    }
}
