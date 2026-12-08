package example.shop.checkout.cleanupfailure;

import example.shop.checkout.OrderPlaced;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.modulith.events.ApplicationModuleListener;

/** Checkout alone plus a listener that always throws, with a short wait in the scenario cleanup. */
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "scenario-cleanup.timeout=2s")
@AutoConfigureRestTestClient
@Import(ThrowingListenerConfiguration.ThrowingListener.class)
class ThrowingListenerConfiguration {

    /** Its publication of every OrderPlaced stays incomplete. Not a component: only imported. */
    static class ThrowingListener {

        @ApplicationModuleListener
        void on(OrderPlaced event) {
            throw new IllegalStateException("This listener always fails");
        }
    }
}
