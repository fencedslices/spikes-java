package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Sub-question 4, with spring.modulith.events.jdbc.schema-initialization.enabled left unset. ScriptUtils logs
 * at debug level, so the log shows whether and when the registry runs its own DDL.
 */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(properties = "logging.level.org.springframework.jdbc.datasource.init=debug")
@Import(PostgresContainer.class)
class EventPublicationOwnershipTests {

    static final String INITIALIZER = "org.springframework.modulith.events.jdbc.DatabaseSchemaInitializer";

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void registrySchemaInitializationIsOnByDefault(CapturedOutput output) throws ClassNotFoundException {
        var initializers = context.getBeanNamesForType(Class.forName(INITIALIZER));
        var log = output.getAll();
        var flyway = log.indexOf("Migrating schema \"public\" to version \"1 - event publication\"");
        var registry = log.indexOf("Executing SQL script from class path resource "
                + "[org/springframework/modulith/events/jdbc/schemas/v2/schema-postgresql.sql]");
        System.out.println("S2 initializer beans: " + initializers.length
                + ", Flyway root V1 at log offset " + flyway + ", registry script at log offset " + registry);

        assertThat(initializers).containsExactly("databaseSchemaInitializer");
        assertThat(flyway).isNotNegative();
        assertThat(registry).isGreaterThan(flyway);
        assertThat(Schema.history(jdbc, "flyway_schema_history")).containsExactly("1 event publication");
    }
}
