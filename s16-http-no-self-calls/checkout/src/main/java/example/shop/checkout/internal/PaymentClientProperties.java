package example.shop.checkout.internal;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The address of the payment service. */
@ConfigurationProperties("payment.client")
record PaymentClientProperties(URI baseUrl) {
}
