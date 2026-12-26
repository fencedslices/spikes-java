package example.shop;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;

class BaseUrlAtStartUpTest {

    @ParameterizedTest
    @ValueSource(strings = { "http://localhost:8080", "http://127.0.0.1:8080", "http://[::1]:8080" })
    void theApplicationDoesNotStartWithABaseUrlOfThisMachine(String url) {
        assertThatThrownBy(() -> new SpringApplicationBuilder(ShopApplication.class)
                .run("--server.port=0", "--payment.client.base-url=" + url))
                .rootCause()
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("payment.client.base-url must not point at this machine: " + url);
    }
}
