package example.resubmission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import example.resubmission.ListenerBehaviour.Mode;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.context.TestPropertySource;

/** A job in the wrong order, resubmit then applyAbandonPolicy, instead of the application's own. */
@TestPropertySource(properties = "resubmission.job.enabled=false")
class SwappedOrderTest extends ResubmissionTestSupport {

    @TestConfiguration(proxyBeanMethods = false)
    @EnableScheduling
    static class SwappedJob {

        private final FailedEventPublications failed;

        SwappedJob(FailedEventPublications failed) {
            this.failed = failed;
        }

        @Scheduled(fixedDelay = 1000)
        void run() {
            failed.resubmit(ResubmissionOptions.defaults().withMinAge(Duration.ofSeconds(1)));
            failed.applyAbandonPolicy();
        }
    }

    @Test
    void resubmitBeforeApplyAbandonPolicyNeverAbandonsAHangingListener() {
        var id = publish(Mode.HANG);

        await().atMost(Duration.ofSeconds(40)).until(() -> attempts(id) >= 6);
        System.out.println("swapped order: row " + row(id) + ", calls " + behaviour.calls(id));
        assertThat(status(id)).isNotEqualTo("ABANDONED");
        assertThat(abandonedOf(id)).isEmpty();
    }
}
