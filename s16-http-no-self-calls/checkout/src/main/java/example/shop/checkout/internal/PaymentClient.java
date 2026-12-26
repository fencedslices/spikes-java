package example.shop.checkout.internal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Calls a payment service outside the application. */
@Component
@EnableConfigurationProperties(PaymentClientProperties.class)
public class PaymentClient {

    private final RestClient client;

    PaymentClient(RestClient.Builder builder, PaymentClientProperties properties) {
        client = builder.baseUrl(properties.baseUrl()).build();
    }

    public String status(String orderId) {
        return client.get().uri("/payments/{orderId}", orderId).retrieve().body(String.class);
    }
}
