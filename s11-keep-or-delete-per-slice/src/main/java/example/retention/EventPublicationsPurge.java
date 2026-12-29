package example.retention;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.core.env.Environment;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.events.AbandonedEventPublications;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.core.TargetEventPublication;
import org.springframework.modulith.events.support.CompletionMode;
import org.springframework.modulith.runtime.ApplicationModulesRuntime;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes a completed event publication once it is older than the retention of its listener's module (0 if the
 * module sets none), and an abandoned one once it is older than the abandoned retention (kept if none is set). A row
 * whose listener belongs to no module is kept.
 */
@Component
@EnableConfigurationProperties(EventPublicationsPurge.Retention.class)
class EventPublicationsPurge {

    @ConfigurationProperties("events.retention")
    record Retention(@DefaultValue Map<String, Duration> slices, @Nullable Duration abandoned) {
    }

    private final CompletedEventPublications completed;
    private final AbandonedEventPublications abandoned;
    private final ApplicationModules modules;
    private final Retention retention;

    EventPublicationsPurge(CompletedEventPublications completed, AbandonedEventPublications abandoned,
            ApplicationModulesRuntime runtime, Retention retention, Environment environment) {
        this.completed = completed;
        this.abandoned = abandoned;
        this.modules = runtime.get();
        this.retention = retention;
        if (CompletionMode.from(environment) == CompletionMode.ARCHIVE) {
            throw new IllegalStateException("The purge cannot delete archived publications; use completion-mode update");
        }
        var unknown = retention.slices().keySet().stream().filter(name -> modules.getModuleByName(name).isEmpty()).toList();
        if (!unknown.isEmpty()) {
            throw new IllegalStateException("events.retention.slices names no application module: " + unknown);
        }
    }

    @Scheduled(cron = "${events.retention.purge.cron}")
    void purge() {
        var now = Instant.now();
        // A row exactly at its retention is deleted; a wall clock cannot tell that instant from the next.
        completed.deletePublications(publication -> module(publication)
                .map(module -> !publication.getCompletionDate().orElseThrow()
                        .plus(retention.slices().getOrDefault(module, Duration.ZERO)).isAfter(now))
                .orElse(false));
        if (retention.abandoned() != null) {
            abandoned.deletePublicationsOlderThan(retention.abandoned());
        }
    }

    /** The module holding the class in the listener id "class.method(parameters)"; empty for any other id. */
    private Optional<String> module(EventPublication publication) {
        var listenerId = ((TargetEventPublication) publication).getTargetIdentifier().getValue();
        return modules.getModuleByType(listenerId.replaceFirst("\\.[^.(]*\\(.*", ""))
                .map(module -> module.getIdentifier().toString());
    }
}
