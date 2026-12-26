package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;

import com.sun.net.httpserver.HttpServer;
import example.shop.checkout.internal.PaymentClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.http.client.FilteredHostException;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

/**
 * Checkout alone, on its own class path, which has no WebClient. A small server on this machine's network address
 * stands in for the outside payment service: the address is not a loopback one.
 */
@ApplicationModuleTest
class CheckoutModuleTest {

    // Started with the class: the application context may be built before a @BeforeAll method runs.
    static final HttpServer outside = startOutsideServer();

    @Autowired PaymentClient payments;
    @Autowired RestClient.Builder builder;

    @AfterAll
    static void stopOutsideServer() {
        outside.stop(0);
    }

    @DynamicPropertySource
    static void paymentAddress(DynamicPropertyRegistry registry) {
        registry.add("payment.client.base-url", () -> "http://" + outside.getAddress().getAddress().getHostAddress()
                + ":" + outside.getAddress().getPort());
    }

    @Test
    void aSliceCallsAnOutsideAddress() {
        assertThat(payments.status("17")).isEqualTo("PAID");
    }

    @Test
    void aCallToThisMachineIsRefused() {
        var client = builder.build();

        assertThatThrownBy(() -> client.get().uri("http://127.0.0.1:8080/payments/17").retrieve().body(String.class))
                .isInstanceOf(FilteredHostException.class)
                .hasMessage("Filtered host '127.0.0.1'");
    }

    private static HttpServer startOutsideServer() {
        try {
            var server = HttpServer.create(new InetSocketAddress(networkAddress(), 0), 0);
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

    private static InetAddress networkAddress() throws SocketException {
        for (var network : NetworkInterface.networkInterfaces().toList()) {
            if (network.isUp() && !network.isLoopback() && !network.isPointToPoint()) {
                for (var address : network.inetAddresses().toList()) {
                    if (address instanceof Inet4Address && !address.isLinkLocalAddress()) {
                        return address;
                    }
                }
            }
        }
        throw new IllegalStateException("This test needs a network address other than loopback");
    }
}
