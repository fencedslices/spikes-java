package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** The nested module billing.invoices gets its own key; the context starts, so the startup check accepts it. */
@TestPropertySource(properties = "events.retention.slices.[billing.invoices]=30d")
class NestedModuleRetentionTest extends RetentionTestSupport {

    @Autowired
    EventPublicationsPurge purge;

    @Test
    void theStartupCheckAcceptsANestedModuleKey() {
        assertThat(purge).isNotNull();
    }

    @Test
    void aNestedModuleWithItsOwnKeyKeepsItsCompletedPublication() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5)).until(() -> !exists(MAIN, "mailing", id)
                && "COMPLETED".equals(status("billing.invoices", id)));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> "COMPLETED".equals(status("billing.invoices", id)));
    }
}
