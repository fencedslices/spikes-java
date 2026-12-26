package example.httpguard;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Set;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.boot.restclient.RestTemplateCustomizer;
import org.springframework.boot.webclient.WebClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import reactor.core.publisher.Mono;

/**
 * Makes every client built from Spring Boot's builders refuse a request to this machine, or to the running
 * application under the machine's own name. Listed as an auto-configuration, so tests declare nothing.
 */
@AutoConfiguration
public class NoSelfCallsAutoConfiguration {

    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]");

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.boot.restclient.RestClientCustomizer")
    static class RestClients {

        @Bean
        RestClientCustomizer noSelfCallsFromRestClient(Environment environment) {
            return builder -> builder.requestInterceptor(interceptor(environment));
        }

        @Bean
        @SuppressWarnings("removal") // Spring Framework 7.1 deprecates RestTemplate
        RestTemplateCustomizer noSelfCallsFromRestTemplate(Environment environment) {
            return template -> template.getInterceptors().add(interceptor(environment));
        }

        private static ClientHttpRequestInterceptor interceptor(Environment environment) {
            return (request, body, execution) -> {
                refuseSelfCall(request.getURI(), environment);
                return execution.execute(request, body);
            };
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.boot.webclient.WebClientCustomizer")
    static class WebClients {

        @Bean
        WebClientCustomizer noSelfCallsFromWebClient(Environment environment) {
            return builder -> builder.filter(ExchangeFilterFunction.ofRequestProcessor(request -> Mono.fromSupplier(() -> {
                refuseSelfCall(request.url(), environment);
                return request;
            })));
        }
    }

    private static void refuseSelfCall(URI url, Environment environment) {
        var host = String.valueOf(url.getHost()).toLowerCase();
        // local.server.port is set once a web server runs, so it is read at the time of the request.
        if (LOOPBACK.contains(host)
                || url.getPort() == environment.getProperty("local.server.port", Integer.class, -2) && isThisMachine(host)) {
            throw new IllegalStateException("Refused: a test must not call its own application over HTTP: " + url);
        }
    }

    private static boolean isThisMachine(String host) {
        try {
            var machine = InetAddress.getLocalHost();
            return host.equalsIgnoreCase(machine.getHostName()) || host.equals(machine.getHostAddress());
        }
        catch (UnknownHostException e) {
            return false;
        }
    }
}
