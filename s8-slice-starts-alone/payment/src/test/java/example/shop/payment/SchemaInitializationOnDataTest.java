package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.modulith.events.core.EventPublicationRepository;

/** A data test imports no event registry, so the registry's schema script stays out even with its switch on. */
@DataJdbcTest(properties = "spring.modulith.events.jdbc.schema-initialization.enabled=true")
class SchemaInitializationOnDataTest {

    @Autowired
    ApplicationContext context;

    @Test
    void startsWithoutTheEventRegistryOrItsSchemaScript() {
        assertThat(context.containsBean("databaseSchemaInitializer")).isFalse();
        assertThat(context.getBeansOfType(EventPublicationRepository.class)).isEmpty();
    }
}
