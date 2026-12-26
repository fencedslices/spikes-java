package example.shop;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;

class BaseUrlAtStartUpTest {

    @Test
    void theApplicationDoesNotStartWithABaseUrlOnLocalhost() {
        assertThatThrownBy(() -> new SpringApplicationBuilder(ShopApplication.class)
                .run("--server.port=0", "--payment.client.base-url=http://localhost:8080"))
                .rootCause()
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("payment.client.base-url must not point at this machine: http://localhost:8080");
    }
}
