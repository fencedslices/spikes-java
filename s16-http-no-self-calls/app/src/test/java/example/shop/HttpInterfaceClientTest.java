package example.shop;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.registry.ImportHttpServices;

/** A client that Spring makes from an interface. Its address is a property of Spring Boot's, not of a slice. */
@SpringBootTest(properties = "spring.http.serviceclient.payments.base-url=http://localhost:8080")
class HttpInterfaceClientTest {

    interface Payments {
        @GetExchange("/payments/17")
        String status();
    }

    @TestConfiguration(proxyBeanMethods = false)
    @ImportHttpServices(group = "payments", types = Payments.class)
    static class Clients {
    }

    @Autowired Payments payments;

    @Test
    void theApplicationStartsAndTheHookRefusesTheCall() {
        assertThatIllegalStateException().isThrownBy(payments::status)
                .withMessage("Refused: a test must not call its own application over HTTP: http://localhost:8080/payments/17");
    }
}
