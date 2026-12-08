package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** The job as recommended: applyAbandonPolicy, then resubmit. */
class AbandonPolicyInJobTest extends ResubmissionTestSupport {

    @Test
    void applyAbandonPolicyAbandonsAThrowingListenerAfterNCalls() {
        var id = publish(Mode.THROW);

        await().atMost(Duration.ofSeconds(20)).until(() -> "ABANDONED".equals(status(id)));
        var calls = behaviour.calls(id);
        System.out.println("throwing listener abandoned by the policy: row " + row(id) + ", calls " + calls);
        assertThat(calls).isEqualTo(3);
        assertThat(attempts(id)).isEqualTo(3);
        assertThat(abandonedOf(id)).hasSize(1);
        await().during(Duration.ofSeconds(4)).atMost(Duration.ofSeconds(5)).until(() -> behaviour.calls(id) == calls);
    }

    @Test
    void applyAbandonPolicyStopsTheHangingLoop() {
        var id = publish(Mode.HANG);

        await().atMost(Duration.ofSeconds(30)).until(() -> "ABANDONED".equals(status(id)));
        var calls = behaviour.calls(id);
        System.out.println("hanging listener abandoned by the policy: row " + row(id) + ", calls " + calls);
        assertThat(attempts(id)).isEqualTo(3);
        assertThat(calls).isEqualTo(3);
        assertThat(abandonedOf(id)).hasSize(1);
        await().during(Duration.ofSeconds(5)).atMost(Duration.ofSeconds(6))
                .until(() -> behaviour.calls(id) == calls && "ABANDONED".equals(status(id)));

        // A hanging call that ends after the abandon still completes the publication.
        behaviour.releaseHangs();
        await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status(id)));
        System.out.println("released after the abandon: row " + row(id));
    }
}
