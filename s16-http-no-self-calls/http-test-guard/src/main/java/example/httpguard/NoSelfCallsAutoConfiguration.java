package example.httpguard;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.http.client.InetAddressFilter;
import org.springframework.context.annotation.Bean;

/**
 * Makes the clients that Spring Boot configures refuse to connect to this machine. Listed as an auto-configuration,
 * so tests declare nothing.
 */
@AutoConfiguration
@ConditionalOnClass(InetAddressFilter.class)
public class NoSelfCallsAutoConfiguration {

    @Bean
    InetAddressFilter noSelfCalls() {
        return address -> !(address.isLoopbackAddress() || address.isAnyLocalAddress());
    }
}
