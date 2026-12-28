package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;

import com.sun.net.httpserver.HttpServer;
import example.shop.checkout.internal.PaymentClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

/** The slice's own client against a stand-in service on localhost: the test class switches the hook off for itself. */
@ApplicationModuleTest
@TestPropertySource(properties = "spring.autoconfigure.exclude=example.httpguard.NoSelfCallsAutoConfiguration")
class CheckoutStandInTest {

    // Started with the class: the application context may be built before a @BeforeAll method runs.
    static final HttpServer standIn = startStandIn();

    @Autowired PaymentClient payments;

    @DynamicPropertySource
    static void paymentAddress(DynamicPropertyRegistry registry) {
        registry.add("payment.client.base-url", () -> "http://localhost:" + standIn.getAddress().getPort());
    }

    @AfterAll
    static void stopStandIn() {
        standIn.stop(0);
    }

    @Test
    void theSlicesClientReachesAStandInOnLocalhost() {
        assertThat(payments.status("17")).isEqualTo("PAID");
    }

    private static HttpServer startStandIn() {
        try {
            var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/payments/17", exchange -> {
                exchange.sendResponseHeaders(200, 4);
                exchange.getResponseBody().write("PAID".getBytes());
                exchange.close();
            });
            server.start();
            return server;
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
