package example.shop.checkout.cleanupfailure;

import java.util.Map;

import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

public class ThrowingListenerSteps {

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcTemplate jdbc;

    @When("a currency is added")
    public void aCurrencyIsAdded() {
        jdbc.update("INSERT INTO checkout_currency (code) VALUES ('USD')");
    }

    @When("a customer places an order of {long} cents")
    public void aCustomerPlacesAnOrder(long cents) {
        http.post().uri("/orders").contentType(MediaType.APPLICATION_JSON).body(Map.of("totalCents", cents))
                .exchange().expectStatus().isCreated();
    }
}
