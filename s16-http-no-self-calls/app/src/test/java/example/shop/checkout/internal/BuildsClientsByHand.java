package example.shop.checkout.internal;

import java.net.http.HttpClient;
import java.util.function.Supplier;

import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.reactive.JdkClientHttpConnector;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;

/** Breaks the rule on purpose, once for each way it covers, and once for each own connection setup. */
@SuppressWarnings("removal") // Spring Framework 7.1 deprecates RestTemplate
class BuildsClientsByHand {

    void build(RestTemplate existing) {
        RestClient.create();
        WebClient.create();
        RestClient.create("https://payments.example.com");
        RestClient.builder();
        RestClient.builder(existing);
        WebClient.builder();
        new RestTemplate();
        new RestTemplateBuilder();
        HttpClient.newHttpClient();
        HttpClient.newBuilder();
        Supplier<RestClient> reference = RestClient::create;
    }

    void ownRequestFactory(RestClient.Builder builder) {
        builder.requestFactory(new JdkClientHttpRequestFactory());
    }

    void ownRequestFactory(RestTemplateBuilder builder) {
        builder.requestFactory(() -> new JdkClientHttpRequestFactory());
    }

    void ownConnector(WebClient.Builder builder) {
        builder.clientConnector(new JdkClientHttpConnector());
    }
}
