package example.shop.checkout.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

public class PlaceOrderSteps {

    @Autowired
    RestTestClient http;

    private long orderId;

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
}
