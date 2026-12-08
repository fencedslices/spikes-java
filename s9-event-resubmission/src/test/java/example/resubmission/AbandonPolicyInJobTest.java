package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** The job calls applyAbandonPolicy before resubmit. */
@TestPropertySource(properties = "resubmission.job.apply-abandon-policy=true")
class AbandonPolicyInJobTest extends ResubmissionTestSupport {

    @Test
    void applyAbandonPolicyStopsTheHangingLoop() {
        var id = publish(Mode.HANG);

        await().atMost(Duration.ofSeconds(30)).until(() -> "ABANDONED".equals(status(id)));
        var calls = behaviour.calls(id);
        System.out.println("hanging listener abandoned by the policy: row " + row(id) + ", calls " + calls);
        assertThat(attempts(id)).isEqualTo(3);
        assertThat(calls).isEqualTo(3);
        assertThat(abandoned.findAll()).singleElement()
                .satisfies(publication -> assertThat(publication.getIdentifier()).isEqualTo(row(id).get("id")));
        await().during(Duration.ofSeconds(5)).atMost(Duration.ofSeconds(6))
                .until(() -> behaviour.calls(id) == calls && "ABANDONED".equals(status(id)));
    }
}
