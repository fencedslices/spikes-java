package example.sharedschema;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One PostgreSQL per application context, for the slices' tests and for starting a slice alone, and the list of
 * tables its migrations filled. Outside example.shop, so no component scan finds it; it comes in through @Import.
 */
@Configuration(proxyBeanMethods = false)
public class TestDatabase {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }

    /** Created after Flyway has run, because the JdbcTemplate waits for the migrations. */
    @Bean
    TablesFilledByMigrations tablesFilledByMigrations(JdbcTemplate jdbc) {
        return TablesFilledByMigrations.readFrom(jdbc);
    }
}
