package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** The mode in application.yml, without the purge. */
@TestPropertySource(properties = "events.retention.purge.enabled=false")
class UpdateModeTest extends RetentionTestSupport {

    @Test
    void aCompletedPublicationStaysWithStatusAndCompletionDate() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", id))
                && "COMPLETED".equals(status("mailing", id)));
        assertThat(row(MAIN, "billing", id).get("completion_date")).isNotNull();
        assertThat(completed.findAll()).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void theSerializedEventHoldsOnlyTheId() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", id)));
        var row = row(MAIN, "billing", id);
        System.out.println("kept row: " + row);
        assertThat(row.get("serialized_event")).isEqualTo("{\"orderId\":\"" + id + "\"}");
        assertThat(row.get("event_type")).isEqualTo("example.retention.ordering.OrderPlaced");
        assertThat(row.get("listener_id"))
                .isEqualTo("example.retention.billing.BillingListener.on(example.retention.ordering.OrderPlaced)");
    }

    @Test
    void aCompletedPublicationIsNotDeliveredAgainByResubmit() {
        var id = publish();
        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", id)));

        resubmit();

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> deliveries.calls("billing", id) == 1 && "COMPLETED".equals(status("billing", id)));
    }
}
