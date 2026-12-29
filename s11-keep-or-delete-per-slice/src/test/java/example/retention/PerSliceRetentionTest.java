package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** application.yml as shipped: billing keeps its completed publications for 30 days, mailing keeps none. */
@TestPropertySource(properties = "test.custom-id-listener=true")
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
    void aNestedModuleWithoutItsOwnKeyIsPurgedThoughItsParentKeeps() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5)).until(() -> deliveries.calls("billing.invoices", id) == 1);
        await().atMost(Duration.ofSeconds(5)).until(() -> !exists(MAIN, "billing.invoices", id));
        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", id)));
    }

    @Test
    void aCompletedPublicationWhoseListenerIdNamesNoModuleIsKept() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5)).until(() -> !exists(MAIN, "mailing", id)
                && "COMPLETED".equals(statusOfListener(CustomIdListener.ID, id)));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> "COMPLETED".equals(statusOfListener(CustomIdListener.ID, id)));
    }

    @Test
    void aKeptPublicationIsPurgedAfterItsRetentionAndNotBefore() {
        var expired = publish("mailing");
        var notYet = publish();
        var fresh = publish();
        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", expired))
                && "FAILED".equals(status("mailing", expired)) && "COMPLETED".equals(status("billing", notYet))
                && "COMPLETED".equals(status("billing", fresh)));

        completedAgo(MAIN, "billing", expired, Duration.ofDays(31));
        completedAgo(MAIN, "billing", notYet, Duration.ofDays(29));

        await().atMost(Duration.ofSeconds(5)).until(() -> !exists(MAIN, "billing", expired));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> "COMPLETED".equals(status("billing", notYet)));
        assertThat(status("billing", fresh)).isEqualTo("COMPLETED");
        assertThat(status("mailing", expired)).isEqualTo("FAILED");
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
