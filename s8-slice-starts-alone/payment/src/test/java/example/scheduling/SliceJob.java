package example.scheduling;

import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * The application's resubmit job, as if a slice had its own. Outside example.shop, so component scanning
 * never finds it; StartsAloneTest adds it with spring.main.sources.
 */
@Configuration
@EnableScheduling
public class SliceJob {

    private final FailedEventPublications failed;

    SliceJob(FailedEventPublications failed) {
        this.failed = failed;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    void resubmit() {
        failed.resubmit(ResubmissionOptions.defaults());
    }
}
