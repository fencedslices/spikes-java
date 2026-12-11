package example.retention;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.core.TargetEventPublication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes a completed event publication once it is older than the retention of its listener's slice. */
@Component
@EnableScheduling
@ConditionalOnBooleanProperty(name = "events.retention.purge.enabled", matchIfMissing = true)
class CompletedPublicationsPurge {

    private final CompletedEventPublications completed;
    private final Map<String, Duration> retentionBySlicePackage;

    CompletedPublicationsPurge(CompletedEventPublications completed, Environment environment) {
        this.completed = completed;
        this.retentionBySlicePackage = Binder.get(environment)
                .bind("events.retention.slices", Bindable.mapOf(String.class, Duration.class))
                .orElse(Map.of());
    }

    @Scheduled(fixedDelayString = "${events.retention.purge.interval:1h}")
    void purge() {
        var now = Instant.now();
        completed.deletePublications(publication -> publication.getCompletionDate()
                .map(completedAt -> !completedAt.plus(retentionOf(publication)).isAfter(now))
                .orElse(false));
    }

    /** The retention of the slice whose package holds the listener; zero for a slice not listed. */
    private Duration retentionOf(EventPublication publication) {
        var listenerId = ((TargetEventPublication) publication).getTargetIdentifier().getValue();
        return retentionBySlicePackage.entrySet().stream()
                .filter(slice -> listenerId.startsWith(slice.getKey() + "."))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(Duration.ZERO);
    }
}
