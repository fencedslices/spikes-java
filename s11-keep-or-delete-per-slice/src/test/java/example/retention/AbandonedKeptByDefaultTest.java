package example.retention;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** application.yml as shipped, so no abandoned retention; a throwing listener is abandoned at its first failure. */
@TestPropertySource(properties = "spring.modulith.events.resubmission.abandon-after-attempts=1")
class AbandonedKeptByDefaultTest extends RetentionTestSupport {

    @Test
    void withoutAnAbandonedRetentionAnAbandonedPublicationIsKept() {
        var id = publish("mailing");
        await().atMost(Duration.ofSeconds(5)).until(() -> "ABANDONED".equals(status("mailing", id)));

        completedAgo(MAIN, "mailing", id, Duration.ofDays(365));

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> "ABANDONED".equals(status("mailing", id)));
    }
}
