package example.shop;

import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Re-sends the failed event publications of every slice. Each slice could have its own job instead, choosing its
 * publications with ResubmissionOptions.withFilter(...). It lives in the application because there is one shared
 * publication table, so one job with one set of options suffices; a job per slice would need @EnableScheduling in
 * each slice; and a job in a slice brings the non-daemon scheduler thread into the slice started alone.
 */
@Component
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
