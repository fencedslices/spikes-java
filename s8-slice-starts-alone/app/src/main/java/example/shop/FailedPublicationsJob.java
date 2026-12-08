package example.shop;

import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Re-sends failed event publications of every slice, so it lives in the application, not in a slice.
 * A slice started alone does not get it, and its JVM can still exit by itself.
 */
@Component
@EnableScheduling
class FailedPublicationsJob {

    private final FailedEventPublications failed;

    FailedPublicationsJob(FailedEventPublications failed) {
        this.failed = failed;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    void resubmit() {
        failed.resubmit(ResubmissionOptions.defaults());
    }
}
