package example.shop.checkout.internal;

import org.springframework.web.reactive.function.client.WebClient;

/** Breaks the rule on purpose. */
class CreatesWebClient {

    WebClient client() {
        return WebClient.create();
    }
}
