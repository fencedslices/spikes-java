package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** No resubmit job, so none of this application's own @EnableScheduling; Moments on, as they are by default. */
@TestPropertySource(properties = { "resubmission.job.enabled=false", "spring.modulith.moments.enabled=true" })
class MomentsTest extends ResubmissionTestSupport {

    @Test
    void modulithMomentsSwitchSchedulingOnSoStalenessRuns() {
        assertThat(context.containsBean("momentsSchedulingConfigurer")).isTrue();
        var id = publish(Mode.HANG);

        await().atMost(Duration.ofSeconds(6)).until(() -> "FAILED".equals(status(id)));
    }
}
