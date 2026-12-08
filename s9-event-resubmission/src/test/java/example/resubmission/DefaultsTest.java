package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.context.TestPropertySource;

/** No resubmit job, so no @EnableScheduling at all, and the default completion mode, delete. */
@TestPropertySource(properties = {
        "resubmission.job.enabled=false",
        "spring.modulith.events.completion-mode=delete",
        "spring.modulith.events.resubmission.abandon-after-attempts=1" })
class DefaultsTest extends ResubmissionTestSupport {

    @Test
    void withoutEnableSchedulingStalenessNeverMarksAHangingListenerFailed() {
        assertThat(context.getBeanNamesForType(ScheduledAnnotationBeanPostProcessor.class)).isEmpty();
        var id = publish(Mode.HANG);

        await().atMost(Duration.ofSeconds(2)).until(() -> "PROCESSING".equals(status(id)));
        await().during(Duration.ofSeconds(5)).atMost(Duration.ofSeconds(6))
                .until(() -> "PROCESSING".equals(status(id)));
    }

    @Test
    void inDeleteModeAnAbandonedPublicationIsDeletedAndNotFound() {
        var id = publish(Mode.THROW);

        await().atMost(Duration.ofSeconds(5)).until(() -> behaviour.calls(id) == 1 && row(id).isEmpty());
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3)).until(() -> behaviour.calls(id) == 1);
        assertThat(effects(id)).isZero();
        assertThat(abandoned.findAll()).isEmpty();
    }
}
