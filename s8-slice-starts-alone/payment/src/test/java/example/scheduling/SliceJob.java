package example.scheduling;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.config.ScheduledTaskHolder;

/**
 * The application's resubmit job, as if a slice had its own, with its own @EnableScheduling. Outside example.shop,
 * so component scanning never finds it; StartsAloneTest adds it with spring.main.sources.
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

    /** Prints what is scheduled, so a test can see in the log that the job really is. */
    @Bean
    ApplicationRunner printTasks(ScheduledTaskHolder holder) {
        return args -> holder.getScheduledTasks().forEach(task -> System.out.println("scheduled task: " + task.getTask()));
    }
}
