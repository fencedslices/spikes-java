package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import example.sharedschema.TestDatabase;
import example.shop.journey.ContextCounter;
import example.shop.journey.JourneyConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.RecordApplicationEvents;

/** A JUnit test with the same configuration as the journeys, so both can share one context. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "logging.level.org.springframework.test.context.cache=debug")
@AutoConfigureRestTestClient
@Import({TestDatabase.class, ContextCounter.class})
@RecordApplicationEvents
class FullStartTest {

    @MockitoBean
    JourneyConfiguration.PaymentProvider paymentProvider;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void everySliceMigratedIntoTheSharedSchema() {
        assertThat(jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname = current_schema() ORDER BY 1",
                String.class)).contains("checkout_order", "payment_charge", "event_publication");
    }

    @Test
    void sharesTheJourneysContext() {
        assertThat(ContextCounter.contextsCreated()).isEqualTo(1);
    }
}
