package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClient;

/** Checkout alone: the hook applies to a slice test too. */
@ApplicationModuleTest
@TestPropertySource(properties = "payment.client.base-url=https://payments.example.com")
class CheckoutSelfCallTest {

    @Autowired RestClient.Builder builder;

    @Test
    void aCallToThisMachineIsRefused() {
        var client = builder.build();

        assertThatIllegalStateException()
                .isThrownBy(() -> client.get().uri("http://localhost:8080/payments/17").retrieve().body(String.class))
                .withMessage("Refused: a test must not call its own application over HTTP: http://localhost:8080/payments/17");
    }
}
