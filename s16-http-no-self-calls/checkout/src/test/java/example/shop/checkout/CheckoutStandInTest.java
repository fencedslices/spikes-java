package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClient;

/** A test class that calls a stand-in service on localhost switches the hook off for itself. */
@ApplicationModuleTest
@TestPropertySource(properties = {
        "payment.client.base-url=https://payments.example.com",
        "spring.autoconfigure.exclude=example.httpguard.NoSelfCallsAutoConfiguration" })
class CheckoutStandInTest {

    @Autowired RestClient.Builder builder;

    @Test
    void aStandInOnLocalhostIsReached() throws IOException {
        var standIn = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        standIn.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, 4);
            exchange.getResponseBody().write("PAID".getBytes());
            exchange.close();
        });
        standIn.start();
        try {
            var url = "http://127.0.0.1:" + standIn.getAddress().getPort() + "/payments/17";

            assertThat(builder.build().get().uri(url).retrieve().body(String.class)).isEqualTo("PAID");
        }
        finally {
            standIn.stop(0);
        }
    }
}
