package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.net.InetAddress;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;

/** The whole application on a real port, with clients from the injected builders calling it. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@SuppressWarnings("removal") // Spring Framework 7.1 deprecates RestTemplate
class SelfCallTest {

    private static final String REFUSED = "Refused: a test must not call its own application over HTTP: ";

    @LocalServerPort int port;
    @Autowired RestClient.Builder restClients;
    @Autowired WebClient.Builder webClients;
    @Autowired RestTemplateBuilder restTemplates;
    @Autowired TestRestTemplate testRestTemplate;

    @Test
    void aRestClientIsRefused() {
        var client = restClients.build();
        for (var host : new String[] { "localhost", "127.0.0.1", "[::1]" }) {
            var url = "http://" + host + ":" + port + "/payments/17";

            assertThatIllegalStateException()
                    .isThrownBy(() -> client.get().uri(url).retrieve().body(String.class))
                    .withMessage(REFUSED + url);
        }
    }

    @Test
    void aWebClientIsRefused() {
        var url = "http://localhost:" + port + "/payments/17";
        var response = webClients.build().get().uri(url).retrieve().bodyToMono(String.class);

        assertThatIllegalStateException().isThrownBy(response::block).withMessage(REFUSED + url);
    }

    @Test
    void aRestTemplateIsRefused() {
        var url = "http://localhost:" + port + "/payments/17";
        var template = restTemplates.build();

        assertThatIllegalStateException().isThrownBy(() -> template.getForObject(url, String.class))
                .withMessage(REFUSED + url);
    }

    @Test
    void theMachinesOwnNameWithTheApplicationsPortIsRefused() throws Exception {
        var url = "http://" + InetAddress.getLocalHost().getHostName() + ":" + port + "/payments/17";
        var client = restClients.build();

        assertThatIllegalStateException().isThrownBy(() -> client.get().uri(url).retrieve().body(String.class))
                .withMessage(REFUSED + url);
    }

    @Test
    void theTestItselfCanCallTheApplicationWithARestTestClient() {
        RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build()
                .get().uri("/payments/17").exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("PAID");
    }

    @Test
    void theTestsTestRestTemplateIsRefusedToo() {
        assertThatIllegalStateException().isThrownBy(() -> testRestTemplate.getForObject("/payments/17", String.class))
                .withMessage(REFUSED + "http://localhost:" + port + "/payments/17");
    }
}
