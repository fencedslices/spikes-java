package example.shop.checkout.internal;

import java.net.http.HttpClient;
import java.util.function.Supplier;

import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;

/** Breaks the rule on purpose, once for each other way it covers. */
@SuppressWarnings("removal") // Spring Framework 7.1 deprecates RestTemplate
class OtherWaysByHand {

    void build(RestTemplate existing) {
        RestClient.builder();
        RestClient.builder(existing);
        RestClient.create("https://payments.example.com");
        WebClient.builder();
        new RestTemplate();
        new RestTemplateBuilder();
        HttpClient.newHttpClient();
        HttpClient.newBuilder();
        Supplier<RestClient> reference = RestClient::create;
    }
}
