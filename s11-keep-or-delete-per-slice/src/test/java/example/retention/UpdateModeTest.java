package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.retention.ordering.OrderPlaced;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** The mode in application.yml, without the purge. */
@TestPropertySource(properties = "events.retention.purge.cron=-")
class UpdateModeTest extends RetentionTestSupport {

    @Test
    void aCompletedPublicationStaysWithStatusAndCompletionDate() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", id))
                && "COMPLETED".equals(status("mailing", id)) && "COMPLETED".equals(status("billing.invoices", id)));
        assertThat(row(MAIN, "billing", id).get("completion_date")).isNotNull();
        assertThat(row(MAIN, "mailing", id).get("completion_date")).isNotNull();
        assertThat(row(MAIN, "billing.invoices", id).get("completion_date")).isNotNull();
        assertThat(completed.findAll()).filteredOn(publication -> publication.getEvent().equals(new OrderPlaced(id)))
                .hasSize(3);
    }

    @Test
    void theSerializedEventHoldsOnlyTheId() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status("billing", id)));
        var row = row(MAIN, "billing", id);
        assertThat(row.get("serialized_event")).isEqualTo("{\"orderId\":\"" + id + "\"}");
        assertThat(row.get("event_type")).isEqualTo("example.retention.ordering.OrderPlaced");
        assertThat(row.get("listener_id"))
                .isEqualTo("example.retention.billing.BillingListener.on(example.retention.ordering.OrderPlaced)");
    }
}
