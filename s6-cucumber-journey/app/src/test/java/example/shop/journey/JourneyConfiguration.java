package example.shop.journey;

import example.sharedschema.TestDatabase;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.RecordApplicationEvents;

/** The context for the journeys: the whole application on a random port, with its own PostgreSQL. */
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "logging.level.org.springframework.test.context.cache=debug")
@AutoConfigureRestTestClient
@Import({TestDatabase.class, ContextCounter.class})
@RecordApplicationEvents
public class JourneyConfiguration {

    /** Stands for an outside system the journey does not call; a Mockito mock in the context. */
    public interface PaymentProvider {
    }

    @MockitoBean
    PaymentProvider paymentProvider;
}
