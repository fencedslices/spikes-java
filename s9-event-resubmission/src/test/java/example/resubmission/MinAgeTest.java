package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "resubmission.job.min-age=3s")
class MinAgeTest extends ResubmissionTestSupport {

    @Test
    void minAgeCountsFromThePublicationNotFromTheLastFailure() {
        var id = publish(Mode.THROW);

        await().atMost(Duration.ofSeconds(10)).until(() -> attempts(id) == 2);
        var published = timestamp(id, "publication_date");
        var firstResubmit = timestamp(id, "last_resubmission_date");
        await().atMost(Duration.ofSeconds(10)).until(() -> attempts(id) == 3);
        var secondResubmit = timestamp(id, "last_resubmission_date");
        System.out.println("min-age 3s: first resubmit after " + Duration.between(published, firstResubmit).toMillis()
                + " ms, second " + Duration.between(firstResubmit, secondResubmit).toMillis() + " ms later");
        assertThat(Duration.between(published, firstResubmit)).isGreaterThanOrEqualTo(Duration.ofSeconds(3));
        assertThat(Duration.between(firstResubmit, secondResubmit)).isLessThan(Duration.ofSeconds(3));
    }

    private Instant timestamp(UUID id, String column) {
        return ((Timestamp) row(id).get(column)).toInstant();
    }
}
