package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import example.shop.checkout.internal.PaymentClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.test.autoconfigure.AutoConfigureMockRestServiceServer;
import org.springframework.http.MediaType;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;

/** Checkout alone, on its own class path, calling an outside address with the hook in place. */
@ApplicationModuleTest
@AutoConfigureMockRestServiceServer
@TestPropertySource(properties = "payment.client.base-url=https://payments.example.com")
class CheckoutModuleTest {

    @Autowired PaymentClient payments;
    @Autowired MockRestServiceServer server;

    @Test
    void aSliceCallsAnOutsideAddress() {
        server.expect(requestTo("https://payments.example.com/payments/17"))
                .andRespond(withSuccess("PAID", MediaType.TEXT_PLAIN));

        assertThat(payments.status("17")).isEqualTo("PAID");
        server.verify();
    }
}
