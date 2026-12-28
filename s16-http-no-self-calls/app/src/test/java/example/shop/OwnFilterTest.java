package example.shop;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.http.client.InetAddressFilter;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.web.client.RestClient;

/** An application with an address filter of its own: its filter and the hook both apply. */
@SpringBootTest
class OwnFilterTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ApplicationsOwnFilter {
        @Bean
        @Primary
        InetAddressFilter ownFilter() {
            return InetAddressFilter.not("192.0.2.1");
        }
    }

    @Autowired RestClient.Builder restClients;

    @Test
    void aSelfCallIsStillRefused() {
        assertRefused("127.0.0.1");
    }

    @Test
    void theApplicationsOwnFilterStillApplies() {
        assertRefused("192.0.2.1");
    }

    private void assertRefused(String host) {
        var url = "http://" + host + ":8080/payments/17";
        var client = restClients.build();

        assertThatThrownBy(() -> client.get().uri(url).retrieve().body(String.class))
                .hasMessage("I/O error on GET request for \"" + url + "\": Filtered host '" + host + "'");
    }
}
