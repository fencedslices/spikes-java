package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.time.Duration;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.modulith.events.EventPublication;
import org.springframework.test.context.TestPropertySource;

/** The job calls resubmit only, never applyAbandonPolicy. A fixed order shows that released hangs do not disturb later tests. */
@TestPropertySource(properties = "resubmission.job.apply-abandon-policy=false")
@TestMethodOrder(MethodOrderer.MethodName.class)
class ResubmitTest extends ResubmissionTestSupport {

    @Test
    void aFailedPublicationIsHandledOnceTheListenerWorksAgain() {
        var id = publish(Mode.THROW);
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(id)));

        behaviour.set(id, Mode.SUCCEED);
        await().atMost(Duration.ofSeconds(10)).until(() -> "COMPLETED".equals(status(id)));
        System.out.println("resubmitted and handled: row " + row(id) + ", calls " + behaviour.calls(id));
        assertThat(behaviour.calls(id)).isEqualTo(2);
    }

    @Test
    void aHangingListenerIsSentAgainAndAgainAndNeverAbandoned() {
        var id = publish(Mode.HANG);

        await().atMost(Duration.ofSeconds(40)).until(() -> attempts(id) >= 6);
        System.out.println("hanging listener: row " + row(id) + ", calls " + behaviour.calls(id));
        assertThat(status(id)).isNotEqualTo("ABANDONED");
        assertThat(behaviour.calls(id)).isGreaterThanOrEqualTo(6);
    }

    @Test
    void aThrowingListenerIsAbandonedWithoutApplyAbandonPolicy() {
        var id = publish(Mode.THROW);

        await().atMost(Duration.ofSeconds(20)).until(() -> "ABANDONED".equals(status(id)));
        var calls = behaviour.calls(id);
        System.out.println("throwing listener abandoned: row " + row(id) + ", calls " + calls);
        // abandon-after-attempts is 3, yet the listener ran 4 times
        assertThat(calls).isEqualTo(4);
        assertThat(attempts(id)).isEqualTo(4);
        assertThat(row(id).get("completion_date")).isNotNull();
        assertThat(abandonedOf(id)).singleElement()
                .satisfies(publication -> assertThat(publication.getStatus()).isEqualTo(EventPublication.Status.ABANDONED));
        await().during(Duration.ofSeconds(4)).atMost(Duration.ofSeconds(5))
                .until(() -> behaviour.calls(id) == calls && "ABANDONED".equals(status(id)));
    }
}
