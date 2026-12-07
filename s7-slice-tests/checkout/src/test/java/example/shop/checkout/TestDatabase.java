package example.shop.checkout;

import java.util.List;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL per test context, started and stopped with the context. */
@TestConfiguration(proxyBeanMethods = false)
class TestDatabase {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }

    static List<String> tables(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname = current_schema() ORDER BY 1",
                String.class);
    }

    static List<String> history(JdbcTemplate jdbc, String table) {
        return jdbc.queryForList("SELECT version || ' ' || description FROM " + table + " ORDER BY installed_rank",
                String.class);
    }
}
