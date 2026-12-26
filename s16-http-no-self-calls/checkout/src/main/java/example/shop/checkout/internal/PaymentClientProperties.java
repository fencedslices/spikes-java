package example.shop.checkout.internal;

import java.net.URI;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The address of the payment service. An address of this machine stops the application at start-up. */
@ConfigurationProperties("payment.client")
record PaymentClientProperties(URI baseUrl) {

    PaymentClientProperties {
        if (Set.of("localhost", "127.0.0.1", "[::1]").contains(String.valueOf(baseUrl.getHost()).toLowerCase())) {
            throw new IllegalArgumentException("payment.client.base-url must not point at this machine: " + baseUrl);
        }
    }
}
