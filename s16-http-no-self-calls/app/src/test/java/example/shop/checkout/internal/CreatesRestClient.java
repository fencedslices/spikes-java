package example.shop.checkout.internal;

import org.springframework.web.client.RestClient;

/** Breaks the rule on purpose. */
class CreatesRestClient {

    RestClient client() {
        return RestClient.create();
    }
}
