package example.retention;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.events.AbandonedEventPublications;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.core.TargetEventPublication;
import org.springframework.modulith.runtime.ApplicationModulesRuntime;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes a completed event publication once it is older than the retention of its listener's slice (0 if the slice
 * sets none), and an abandoned one once it is older than the abandoned retention (kept if none is set). A row whose
 * listener belongs to no slice is kept.
 */
@Component
@EnableConfigurationProperties(CompletedPublicationsPurge.Retention.class)
class CompletedPublicationsPurge {

    @ConfigurationProperties("events.retention")
    record Retention(@Nullable Map<String, Duration> slices, @Nullable Duration abandoned) {
    }

    private final CompletedEventPublications completed;
    private final AbandonedEventPublications abandoned;
    private final ApplicationModules modules;
    private final Map<String, Duration> slices;
    private final @Nullable Duration abandonedRetention;

    CompletedPublicationsPurge(CompletedEventPublications completed, AbandonedEventPublications abandoned,
            ApplicationModulesRuntime runtime, Retention retention) {
        this.completed = completed;
        this.abandoned = abandoned;
        this.modules = runtime.get();
        this.slices = retention.slices() == null ? Map.of() : retention.slices();
        this.abandonedRetention = retention.abandoned();
        var unknown = slices.keySet().stream().filter(name -> modules.getModuleByName(name).isEmpty()).toList();
        if (!unknown.isEmpty()) {
            throw new IllegalStateException("events.retention.slices names no application module: " + unknown);
        }
    }

    @Scheduled(cron = "${events.retention.purge.cron}")
    void purge() {
        var now = Instant.now();
        completed.deletePublications(publication -> slice(publication)
                .map(slice -> !publication.getCompletionDate().orElseThrow()
                        .plus(slices.getOrDefault(slice, Duration.ZERO)).isAfter(now))
                .orElse(false));
        if (abandonedRetention != null) {
            abandoned.deletePublicationsOlderThan(abandonedRetention);
        }
    }

    /** The name of the module that holds the listener's class; empty for a listener id that is not a method. */
    private Optional<String> slice(EventPublication publication) {
        var listenerId = ((TargetEventPublication) publication).getTargetIdentifier().getValue();
        var method = listenerId.contains("(") ? listenerId.substring(0, listenerId.indexOf('(')) : "";
        return method.contains(".")
                ? modules.getModuleByType(method.substring(0, method.lastIndexOf('.'))).map(module -> module.getIdentifier().toString())
                : Optional.empty();
    }
}
