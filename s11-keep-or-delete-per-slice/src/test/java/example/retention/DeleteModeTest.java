package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {"spring.modulith.events.completion-mode=delete", "events.retention.purge.cron=-"})
class DeleteModeTest extends RetentionTestSupport {

    @Test
    void aCompletedPublicationIsDeletedForEverySlice() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5))
                .until(() -> deliveries.calls("billing", id) == 1 && deliveries.calls("mailing", id) == 1);
        await().atMost(Duration.ofSeconds(5))
                .until(() -> !exists(MAIN, "billing", id) && !exists(MAIN, "mailing", id));
        assertThat(completed.findAll()).isEmpty();
    }
}
