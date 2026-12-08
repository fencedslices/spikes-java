package example.shop.checkout.cleanupfailure;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClasspathResource;

import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.junit.platform.testkit.engine.Event;

/**
 * Runs the Cucumber feature in cleanup-failure on its own, with a listener that always throws, and checks which
 * scenario the scenario cleanup fails, and why. No suite selects that feature.
 */
class ScenarioCleanupFailureTest {

    private static final String OPEN_PUBLICATION = "OrderPlaced[orderId=1, totalCents=990] -> "
            + "example.shop.checkout.cleanupfailure.ThrowingListenerConfiguration$ThrowingListener"
            + ".on(example.shop.checkout.OrderPlaced) (FAILED)";

    @Test
    void eachScenarioThatBreaksTheRulesFailsWithItsCause() {
        Map<String, String> failures = EngineTestKit.engine("cucumber")
                .configurationParameter(GLUE_PROPERTY_NAME,
                        "example.shop.checkout.cleanupfailure,example.sharedschema.cucumber")
                .selectors(selectClasspathResource("cleanup-failure/cleanup_failures.feature"))
                .execute()
                .testEvents().failed().stream()
                .collect(Collectors.toMap(event -> event.getTestDescriptor().getDisplayName(),
                        ScenarioCleanupFailureTest::message));

        // The README quotes these messages.
        failures.forEach((scenario, message) -> System.out.println(scenario + ": " + message));
        assertThat(failures).containsOnlyKeys("A scenario that changes a table the migrations filled",
                "A scenario that leaves a publication open", "The scenario after the open publication");
        assertThat(failures.get("A scenario that changes a table the migrations filled"))
                .contains("rows in checkout_currency, a table the migrations filled", "expected: 1", "but was: 2");
        assertThat(failures.get("A scenario that leaves a publication open"))
                .contains("open event publications after the scenario", OPEN_PUBLICATION);
        assertThat(failures.get("The scenario after the open publication"))
                .contains("open event publications before the scenario", OPEN_PUBLICATION);
    }

    private static String message(Event event) {
        return event.getRequiredPayload(TestExecutionResult.class).getThrowable().orElseThrow().getMessage();
    }
}
