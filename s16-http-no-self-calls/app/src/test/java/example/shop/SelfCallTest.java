package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.FilteredHostException;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.reactive.ClientHttpConnectorBuilder;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.reactive.JdkClientHttpConnector;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;

/** The whole application on a real port, with clients from the injected builders calling it. */
@SuppressWarnings("removal") // Spring Framework 7.1 deprecates RestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class SelfCallTest {

    @LocalServerPort int port;
    @Autowired RestClient.Builder restClients;
    @Autowired WebClient.Builder webClients;
    @Autowired RestTemplateBuilder restTemplates;
    @Autowired TestRestTemplate testRestTemplate;
    @Autowired ClientHttpRequestFactoryBuilder<?> requestFactories;
    @Autowired HttpClientSettings settings;
    @Autowired ClientHttpConnectorBuilder<?> connectors;

    @Test
    void aRestClientIsRefused() {
        var url = url("127.0.0.1");

        assertThatThrownBy(() -> get(restClients.build(), url)).isInstanceOf(ResourceAccessException.class)
                .hasMessage(refused(url));
    }

    @Test
    void otherSpellingsOfThisMachineAreRefused() {
        var client = restClients.build();
        for (var host : new String[] { "localhost", "[::1]", "0.0.0.0", "localhost." }) {
            assertThatThrownBy(() -> get(client, url(host))).as(host)
                    .hasRootCauseInstanceOf(FilteredHostException.class);
        }
    }

    @Test
    void aWebClientIsRefused() {
        var response = webClients.build().get().uri(url("127.0.0.1")).retrieve().bodyToMono(String.class);

        assertThatThrownBy(response::block).isInstanceOf(WebClientRequestException.class)
                .hasMessage("Filtered host '127.0.0.1'");
    }

    @Test
    void aRestTemplateIsRefused() {
        var url = url("127.0.0.1");
        var template = restTemplates.build();

        assertThatThrownBy(() -> template.getForObject(url, String.class)).isInstanceOf(ResourceAccessException.class)
                .hasMessage(refused(url));
    }

    @Test
    void theTestsTestRestTemplateIsRefusedToo() {
        assertThatThrownBy(() -> testRestTemplate.getForObject("/payments/17", String.class))
                .hasRootCauseInstanceOf(FilteredHostException.class);
    }

    @Test
    void theTestItselfCanCallTheApplicationWithARestTestClient() {
        RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build()
                .get().uri("/payments/17").exchange()
                .expectStatus().isOk()
                .expectBody(String.class).isEqualTo("PAID");
    }

    @Test
    void anOwnRequestFactoryGetsThrough() {
        var client = restClients.requestFactory(new JdkClientHttpRequestFactory()).build();

        assertThat(get(client, url("127.0.0.1"))).isEqualTo("PAID");
    }

    @Test
    void anOwnConnectorGetsThrough() {
        var client = webClients.clientConnector(new JdkClientHttpConnector()).build();

        assertThat(client.get().uri(url("127.0.0.1")).retrieve().bodyToMono(String.class).block()).isEqualTo("PAID");
    }

    @Test
    void aFactoryFromSpringBootsBuilderIsFilteredOnlyWithTheSettings() {
        var without = restClients.clone().requestFactory(requestFactories.build()).build();
        var ownTimeout = settings.withReadTimeout(Duration.ofSeconds(2));
        var with = restClients.clone().requestFactory(requestFactories.build(ownTimeout)).build();
        var url = url("127.0.0.1");

        assertThat(get(without, url)).isEqualTo("PAID");
        assertThatThrownBy(() -> get(with, url)).hasMessage(refused(url));
    }

    @Test
    void aConnectorFromSpringBootsBuilderWithTheSettingsIsFiltered() {
        var connector = connectors.build(settings.withReadTimeout(Duration.ofSeconds(2)));
        var response = webClients.clientConnector(connector).build()
                .get().uri(url("127.0.0.1")).retrieve().bodyToMono(String.class);

        assertThatThrownBy(response::block).isInstanceOf(WebClientRequestException.class)
                .hasMessage("Filtered host '127.0.0.1'");
    }

    @Test
    void aRestTemplateWithAnOwnRequestFactoryCannotBeBuilt() {
        var builder = restTemplates.requestFactory(() -> new JdkClientHttpRequestFactory());

        assertThatIllegalStateException().isThrownBy(builder::build)
                .withMessage("Unable to set InetAddress filter using reflection");
    }

    private String url(String host) {
        return "http://" + host + ":" + port + "/payments/17";
    }

    private static String get(RestClient client, String url) {
        return client.get().uri(url).retrieve().body(String.class);
    }

    private static String refused(String url) {
        return "I/O error on GET request for \"" + url + "\": Filtered host '127.0.0.1'";
    }
}
