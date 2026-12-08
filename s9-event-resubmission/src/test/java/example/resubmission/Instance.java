package example.resubmission;

import example.resubmission.ListenerBehaviour.Mode;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One running application on a database that outlives it, as an instance of a deployed service would. The properties are command-line arguments, so they win over application.yml. */
record Instance(ConfigurableApplicationContext context) implements AutoCloseable {

    static Instance start(PostgreSQLContainer database, String... properties) {
        return new Instance(new SpringApplicationBuilder(ResubmissionApplication.class)
                .properties("spring.datasource.url=" + database.getJdbcUrl(),
                        "spring.datasource.username=" + database.getUsername(),
                        "spring.datasource.password=" + database.getPassword())
                .run(Arrays.stream(properties).map(property -> "--" + property).toArray(String[]::new)));
    }

    ListenerBehaviour behaviour() {
        return context.getBean(ListenerBehaviour.class);
    }

    UUID publish(Mode mode) {
        var id = UUID.randomUUID();
        behaviour().set(id, mode);
        context.getBean(TransactionTemplate.class).executeWithoutResult(
                status -> context.publishEvent(new WorkRequested(id)));
        return id;
    }

    String status(UUID id) {
        var statuses = jdbc().queryForList("SELECT status FROM event_publication WHERE serialized_event LIKE ?",
                String.class, "%" + id + "%");
        return statuses.isEmpty() ? null : statuses.getFirst();
    }

    int effects(UUID id) {
        return jdbc().queryForObject("SELECT count(*) FROM resubmission_effect WHERE event_id = ?", Integer.class, id);
    }

    private JdbcTemplate jdbc() {
        return context.getBean(JdbcTemplate.class);
    }

    @Override
    public void close() {
        behaviour().releaseHangs();
        context.close();
    }
}
