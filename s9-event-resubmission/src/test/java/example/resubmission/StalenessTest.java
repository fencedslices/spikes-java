package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Staleness alone: the job runs, but its minimum age keeps it from sending anything again. */
@TestPropertySource(properties = "resubmission.job.min-age=1h")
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
}
