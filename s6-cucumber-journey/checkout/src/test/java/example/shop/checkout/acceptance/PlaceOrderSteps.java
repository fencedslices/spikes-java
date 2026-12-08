package example.shop.checkout.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.jdbc.JdbcTestUtils;
import org.springframework.test.web.servlet.client.RestTestClient;

public class PlaceOrderSteps {

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcTemplate jdbc;

    private long orderId;

    @Given("no order is left from an earlier scenario")
    public void noOrderIsLeft() {
        assertThat(JdbcTestUtils.countRowsInTable(jdbc, "checkout_order")).isZero();
    }

    @When("a customer places an order of {long} cents")
    public void aCustomerPlacesAnOrder(long cents) {
        orderId = http.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("totalCents", cents))
                .exchange().expectStatus().isCreated()
                .expectBody(Long.class).returnResult().getResponseBody();
    }

    @Then("the order's total is {long} cents")
    public void theOrdersTotalIs(long cents) {
        assertThat(http.get().uri("/orders/{id}/total", orderId).exchange().expectStatus().isOk()
                .expectBody(Long.class).returnResult().getResponseBody()).isEqualTo(cents);
    }

    @Then("the currencies and the migration history are still there")
    public void filledTablesAreKept() {
        assertThat(jdbc.queryForList("SELECT code FROM checkout_currency", String.class)).containsExactly("EUR");
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history_checkout ORDER BY installed_rank",
                String.class)).endsWith("1", "2");
        assertThat(JdbcTestUtils.countRowsInTable(jdbc, "flyway_schema_history")).isPositive();
    }
}
