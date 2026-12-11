package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {"spring.modulith.events.completion-mode=delete", "events.retention.purge.enabled=false"})
class DeleteModeTest extends RetentionTestSupport {

    @Test
    void aCompletedPublicationIsDeletedForEverySlice() {
        var id = publish();

        await().atMost(Duration.ofSeconds(5))
                .until(() -> deliveries.calls("billing", id) == 1 && deliveries.calls("mailing", id) == 1);
        await().atMost(Duration.ofSeconds(5))
                .until(() -> !exists(MAIN, "billing", id) && !exists(MAIN, "mailing", id));
        assertThat(completed.findAll()).isEmpty();
    }

    @Test
    void theCompletionModeIsOnePropertyForTheWholeApplication() throws IOException {
        var names = new ArrayList<String>();
        var property = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]*completion-mode[^\"]*)\"");
        for (var url : Collections.list(getClass().getClassLoader().getResources("META-INF/spring-configuration-metadata.json"))) {
            try (var in = url.openStream()) {
                property.matcher(new String(in.readAllBytes())).results().forEach(match -> names.add(match.group(1)));
            }
        }
        assertThat(names).containsExactly("spring.modulith.events.completion-mode");
    }
}
