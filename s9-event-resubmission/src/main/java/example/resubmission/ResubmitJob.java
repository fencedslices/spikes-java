package example.resubmission;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sends failed event publications again. Its @EnableScheduling also runs Spring Modulith's staleness check. */
@Component
@EnableScheduling
@ConditionalOnBooleanProperty(name = "resubmission.job.enabled", matchIfMissing = true)
class ResubmitJob {

    private final FailedEventPublications failed;
    private final Duration minAge;
    private final boolean applyAbandonPolicy;

    ResubmitJob(FailedEventPublications failed,
            @Value("${resubmission.job.min-age:1m}") Duration minAge,
            @Value("${resubmission.job.apply-abandon-policy:false}") boolean applyAbandonPolicy) {
        this.failed = failed;
        this.minAge = minAge;
        this.applyAbandonPolicy = applyAbandonPolicy;
    }

    @Scheduled(fixedDelayString = "${resubmission.job.interval:1m}")
    void run() {
        // Before resubmit: resubmit moves every failed publication to RESUBMITTED, where the policy no longer sees it.
        if (applyAbandonPolicy) {
            failed.applyAbandonPolicy();
        }
        failed.resubmit(ResubmissionOptions.defaults().withMinAge(minAge));
    }
}
