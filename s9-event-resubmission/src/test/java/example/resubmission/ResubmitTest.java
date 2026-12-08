package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.events.EventPublication;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.context.TestPropertySource;

/** The job calls resubmit only, never applyAbandonPolicy. Moments are on, as they are by default. */
@TestPropertySource(properties = "spring.modulith.moments.enabled=true")
class ResubmitTest extends ResubmissionTestSupport {

    @Test
    void modulithMomentsAlsoSwitchSchedulingOn() {
        assertThat(context.containsBean("momentsSchedulingConfigurer")).isTrue();
        assertThat(context.getBeanNamesForType(ScheduledAnnotationBeanPostProcessor.class)).isNotEmpty();
    }

    @Test
    void aFailedPublicationIsHandledOnceTheListenerWorksAgain() {
        var id = publish(Mode.THROW);
        await().atMost(Duration.ofSeconds(5)).until(() -> "FAILED".equals(status(id)));

        behaviour.set(id, Mode.SUCCEED);
        await().atMost(Duration.ofSeconds(10)).until(() -> "COMPLETED".equals(status(id)));
        System.out.println("resubmitted and handled: row " + row(id) + ", calls " + behaviour.calls(id));
        assertThat(effects(id)).isEqualTo(1);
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
        assertThat(abandoned.findAll()).singleElement().satisfies(publication -> {
            assertThat(publication.getIdentifier()).isEqualTo(row(id).get("id"));
            assertThat(publication.getStatus()).isEqualTo(EventPublication.Status.ABANDONED);
        });
        await().during(Duration.ofSeconds(4)).atMost(Duration.ofSeconds(5))
                .until(() -> behaviour.calls(id) == calls && "ABANDONED".equals(status(id)));
    }

    @Test
    void aHangingListenerIsSentAgainAndAgainAndNeverAbandoned() {
        var id = publish(Mode.HANG);

        await().atMost(Duration.ofSeconds(40)).until(() -> attempts(id) >= 6);
        System.out.println("hanging listener: row " + row(id) + ", calls " + behaviour.calls(id));
        assertThat(status(id)).isNotEqualTo("ABANDONED");
        assertThat(behaviour.calls(id)).isGreaterThanOrEqualTo(6);
    }
}
