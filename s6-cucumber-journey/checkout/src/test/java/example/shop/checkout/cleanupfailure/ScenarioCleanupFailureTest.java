package example.shop.checkout.cleanupfailure;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClasspathResource;

import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.junit.platform.testkit.engine.Event;

/**
 * Runs the Cucumber feature in cleanup-failure on its own, with a listener that always throws, and checks that the
 * scenario cleanup fails both scenarios and names the open publication. No suite selects that feature.
 */
class ScenarioCleanupFailureTest {

    @Test
    void anOpenPublicationFailsTheScenarioThatLeftItAndTheNextOne() {
        var failures = EngineTestKit.engine("cucumber")
                .configurationParameter(GLUE_PROPERTY_NAME,
                        "example.shop.checkout.cleanupfailure,example.sharedschema.cucumber")
                .selectors(selectClasspathResource("cleanup-failure/listener_throws.feature"))
                .execute()
                .testEvents().failed().stream()
                .map(ScenarioCleanupFailureTest::message)
                .toList();

        failures.forEach(System.out::println);
        assertThat(failures).hasSize(2);
        assertThat(failures.get(0)).contains("open event publications after the scenario",
                "OrderPlaced[orderId=1, totalCents=990] -> ", "ThrowingListener.on(example.shop.checkout.OrderPlaced) (FAILED)");
        assertThat(failures.get(1)).contains("open event publications before the scenario",
                "OrderPlaced[orderId=1, totalCents=990] -> ", "ThrowingListener.on(example.shop.checkout.OrderPlaced) (FAILED)");
    }

    private static String message(Event event) {
        return event.getRequiredPayload(TestExecutionResult.class).getThrowable().orElseThrow().getMessage();
    }
}
