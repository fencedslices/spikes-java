package example.retention;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Starts the application with settings the purge refuses; each start must fail. */
class StartupTest {

    private static final PostgreSQLContainer database = new PostgreSQLContainer("postgres:18-alpine");

    @BeforeAll
    static void startDatabase() {
        database.start();
    }

    @AfterAll
    static void stopDatabase() {
        database.stop();
    }

    @ParameterizedTest
    @ValueSource(strings = {"bill", "biling", "[example.retention.billing]"})
    void aRetentionForANameThatIsNoModuleStopsTheStart(String key) {
        assertThatThrownBy(() -> start("events.retention.slices." + key + "=30d"))
                .rootCause().hasMessageStartingWith("events.retention.slices names no application module: [")
                .hasMessageContaining(key.replace("[", "").replace("]", ""));
    }

    @Test
    void archiveModeStopsTheStart() {
        assertThatThrownBy(() -> start("spring.modulith.events.completion-mode=archive"))
                .rootCause().hasMessageContaining("cannot delete archived publications");
    }

    private static void start(String property) {
        new SpringApplicationBuilder(RetentionApplication.class).run(
                "--spring.datasource.url=" + database.getJdbcUrl(),
                "--spring.datasource.username=" + database.getUsername(),
                "--spring.datasource.password=" + database.getPassword(),
                "--" + property).close();
    }
}
