package example.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import example.retention.ordering.OrderPlaced;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Applications started one after the other on one PostgreSQL, with application.yml as shipped. */
class RestartTest {

    private static final PostgreSQLContainer database = new PostgreSQLContainer("postgres:18-alpine");

    @BeforeAll
    static void startDatabase() {
        database.start();
    }

    @AfterAll
    static void stopDatabase() {
        database.stop();
    }

    @Test
    void afterARestartOnlyTheUnfinishedPublicationIsSentAgain() {
        var id = UUID.randomUUID();

        try (var first = start()) {
            first.getBean(Deliveries.class).fail("mailing", id);
            first.getBean(TransactionTemplate.class).executeWithoutResult(status -> first.publishEvent(new OrderPlaced(id)));
            await().atMost(Duration.ofSeconds(5)).until(() -> "COMPLETED".equals(status(first, "billing", id))
                    && "FAILED".equals(status(first, "mailing", id)));
        }

        try (var second = start()) {
            var deliveries = second.getBean(Deliveries.class);
            await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                    .until(() -> deliveries.calls("mailing", id) == 0 && "FAILED".equals(status(second, "mailing", id)));

            var failed = second.getBean(FailedEventPublications.class);
            failed.applyAbandonPolicy();
            failed.resubmit(ResubmissionOptions.defaults());

            await().atMost(Duration.ofSeconds(5)).until(() -> status(second, "mailing", id) == null);
            assertThat(deliveries.calls("mailing", id)).isEqualTo(1);
            assertThat(deliveries.calls("billing", id)).isZero();
            assertThat(status(second, "billing", id)).isEqualTo("COMPLETED");
        }
    }

    @Test
    void aRetentionForANameThatIsNoModuleStopsTheStart() {
        assertThatThrownBy(() -> start("events.retention.slices.[example.retention.bill]=30d").close())
                .rootCause().hasMessageContaining("events.retention.slices names no application module: [example.retention.bill]");
    }

    private static ConfigurableApplicationContext start(String... properties) {
        return new SpringApplicationBuilder(RetentionApplication.class).run(Stream.concat(Stream.of(
                        "spring.datasource.url=" + database.getJdbcUrl(),
                        "spring.datasource.username=" + database.getUsername(),
                        "spring.datasource.password=" + database.getPassword(),
                        "events.retention.purge.cron=* * * * * *"), Arrays.stream(properties))
                .map(property -> "--" + property).toArray(String[]::new));
    }

    private static String status(ConfigurableApplicationContext context, String slice, UUID id) {
        var statuses = context.getBean(JdbcTemplate.class).queryForList(
                "SELECT status FROM event_publication WHERE listener_id LIKE ? AND serialized_event LIKE ?",
                String.class, "example.retention." + slice + ".%", "%" + id + "%");
        return statuses.isEmpty() ? null : statuses.getFirst();
    }
}
