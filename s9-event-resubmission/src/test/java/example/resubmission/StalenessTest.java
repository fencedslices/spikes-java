package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** The job's minimum age of 3 s keeps it from sending anything again before the staleness checks below end. */
@TestPropertySource(properties = "resubmission.job.min-age=3s")
class StalenessTest extends ResubmissionTestSupport {

    @Test
    void aThrowingListenerIsFailedAtOnceNotByStaleness() {
        var start = Instant.now();
        var id = publish(Mode.THROW);

        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(id)));
        var elapsed = Duration.between(start, Instant.now());
        System.out.println("throwing listener: FAILED after " + elapsed.toMillis() + " ms, row " + row(id));
        assertThat(elapsed).isLessThan(Duration.ofSeconds(2));
        assertThat(attempts(id)).isEqualTo(1);
        assertThat(row(id).get("completion_date")).isNull();
    }

    @Test
    void aHangingListenerIsFailedByStalenessAfterTheProcessingTime() {
        var start = Instant.now();
        var id = publish(Mode.HANG);

        await().atMost(Duration.ofSeconds(2)).until(() -> "PROCESSING".equals(status(id)));
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(id)));
        var elapsed = Duration.between(start, Instant.now());
        System.out.println("hanging listener: FAILED after " + elapsed.toMillis() + " ms, row " + row(id));
        assertThat(elapsed).isBetween(Duration.ofSeconds(2), Duration.ofSeconds(4));
        assertThat(attempts(id)).isEqualTo(1);
        assertThat(behaviour.calls(id)).isEqualTo(1);
    }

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

    private Instant timestamp(java.util.UUID id, String column) {
        return ((Timestamp) row(id).get(column)).toInstant();
    }
}
