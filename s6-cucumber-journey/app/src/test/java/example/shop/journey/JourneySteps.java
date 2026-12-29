package example.shop.journey;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;

import example.shop.checkout.Checkout;
import example.shop.checkout.OrderPlaced;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.awaitility.Awaitility;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.jdbc.JdbcTestUtils;
import org.springframework.test.web.servlet.client.RestTestClient;

public class JourneySteps {

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationEvents events;

    @Autowired
    Checkout checkout;

    @Autowired
    JourneyConfiguration.PaymentProvider paymentProvider;

    private long orderId;

    @Given("no row is left from an earlier scenario")
    public void noRowIsLeft() {
        for (var table : new String[] {"checkout_order", "payment_charge", "event_publication"}) {
            assertThat(JdbcTestUtils.countRowsInTable(jdbc, table)).as(table).isZero();
        }
    }

    @When("a customer places an order of {long} cents")
    public void aCustomerPlacesAnOrder(long cents) {
        assertThat(Mockito.mockingDetails(paymentProvider).isMock()).isTrue();
        orderId = http.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("totalCents", cents))
                .exchange().expectStatus().isCreated()
                .expectBody(Long.class).returnResult().getResponseBody();
    }

    @Then("payment charges {long} cents for that order")
    public void paymentCharges(long cents) {
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForList(
                "SELECT amount_cents FROM payment_charge WHERE order_id = ?", Long.class, orderId))
                .containsExactly(cents));
    }

    @Then("checkout published OrderPlaced for that order")
    public void checkoutPublishedOrderPlaced() {
        // The event was published on the server's request thread; ApplicationEvents records only the test's own thread.
        assertThat(events.stream(OrderPlaced.class)).isEmpty();
        // Spring Modulith's publication registry recorded it, and payment's listener completed it.
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.queryForList(
                "SELECT completion_date IS NOT NULL FROM event_publication WHERE event_type = ? AND serialized_event LIKE ?",
                Boolean.class, OrderPlaced.class.getName(), "%\"orderId\":" + orderId + ",%")).containsExactly(true));
    }

    @Then("an event published on the step's own thread is recorded for this scenario only")
    public void anEventOnTheStepsThreadIsRecorded() {
        var ownOrder = checkout.placeOrder(1);
        assertThat(events.stream(OrderPlaced.class).map(OrderPlaced::orderId)).containsExactly(ownOrder);
    }

    @Then("this scenario runs in the one shared application context")
    public void oneSharedContext() {
        assertThat(ContextCounter.contextsCreated()).isEqualTo(1);
    }
}
