package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Sub-question 4, the workaround: set the property to false explicitly, and Flyway alone creates the table. */
@SpringBootTest(properties = "spring.modulith.events.jdbc.schema-initialization.enabled=false")
@Import(PostgresContainer.class)
class SchemaInitializationOffTests {

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void noRegistryInitializerWhenSwitchedOff() throws ClassNotFoundException {
        var initializer = Class.forName(EventPublicationOwnershipTests.INITIALIZER);

        assertThat(context.getBeanNamesForType(initializer)).isEmpty();
        assertThat(Schema.tables(jdbc)).contains("event_publication");
        assertThat(Schema.history(jdbc, "flyway_schema_history")).containsExactly("1 event publication");
    }
}
