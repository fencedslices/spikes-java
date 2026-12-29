package example.retention;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** A throwing listener is abandoned at its first failure; abandoned publications are kept 7 days. */
@TestPropertySource(properties = {"spring.modulith.events.resubmission.abandon-after-attempts=1",
        "events.retention.abandoned=7d"})
class AbandonedRetentionTest extends RetentionTestSupport {

    @Test
    void anAbandonedPublicationOutlivesItsSlicesRetentionAndGoesAfterItsOwn() {
        var id = publish("mailing");
        await().atMost(Duration.ofSeconds(5)).until(() -> "ABANDONED".equals(status("mailing", id)));

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> "ABANDONED".equals(status("mailing", id)));

        completedAgo(MAIN, "mailing", id, Duration.ofDays(6));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> "ABANDONED".equals(status("mailing", id)));

        completedAgo(MAIN, "mailing", id, Duration.ofDays(2));
        await().atMost(Duration.ofSeconds(5)).until(() -> !exists(MAIN, "mailing", id));
    }
}
