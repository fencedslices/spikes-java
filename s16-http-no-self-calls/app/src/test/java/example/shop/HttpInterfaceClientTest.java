package example.shop;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.registry.HttpServiceGroup.ClientType;
import org.springframework.web.service.registry.ImportHttpServices;

/** Clients that Spring makes from interfaces. Their addresses are properties of Spring Boot's, not of a slice. */
@SpringBootTest(properties = {
        "spring.http.serviceclient.blocking.base-url=http://127.0.0.1:8080",
        "spring.http.serviceclient.reactive.base-url=http://127.0.0.1:8080" })
class HttpInterfaceClientTest {

    interface Payments {
        @GetExchange("/payments/17")
        String status();
    }

    interface ReactivePayments {
        @GetExchange("/payments/17")
        String status();
    }

    @TestConfiguration(proxyBeanMethods = false)
    @ImportHttpServices(group = "blocking", types = Payments.class)
    @ImportHttpServices(group = "reactive", types = ReactivePayments.class, clientType = ClientType.WEB_CLIENT)
    static class Clients {
    }

    @Autowired Payments payments;
    @Autowired ReactivePayments reactivePayments;

    @Test
    void aClientOnARestClientIsRefused() {
        assertThatThrownBy(payments::status).hasMessage(
                "I/O error on GET request for \"http://127.0.0.1:8080/payments/17\": Filtered host '127.0.0.1'");
    }

    @Test
    void aClientOnAWebClientIsRefused() {
        assertThatThrownBy(reactivePayments::status).isInstanceOf(WebClientRequestException.class)
                .hasMessage("Filtered host '127.0.0.1'");
    }
}
