package example.list;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sends failed event publications again, as in s9-event-resubmission. Its @EnableScheduling also runs the staleness check. */
@Component
@EnableScheduling
@ConditionalOnBooleanProperty(name = "resubmission.job.enabled", matchIfMissing = true)
class ResubmitJob {

    private final FailedEventPublications failed;
    private final Duration minAge;

    ResubmitJob(FailedEventPublications failed, @Value("${resubmission.job.min-age:1m}") Duration minAge) {
        this.failed = failed;
        this.minAge = minAge;
    }

    @Scheduled(fixedDelayString = "${resubmission.job.interval:1m}")
    void run() {
        failed.applyAbandonPolicy();
        failed.resubmit(ResubmissionOptions.defaults().withMinAge(minAge));
    }
}
