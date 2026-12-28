package example.httpguard;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.InetAddressFilter;
import org.springframework.context.annotation.Bean;

/**
 * Makes the clients that Spring Boot configures refuse to connect to this machine. Listed as an auto-configuration,
 * so tests declare nothing. It adds its filter to the client settings and declares no filter bean, so an
 * application's own filter bean keeps working beside it.
 */
@AutoConfiguration
@ConditionalOnClass(HttpClientSettings.class)
public class NoSelfCallsAutoConfiguration {

    @Bean
    static BeanPostProcessor noSelfCalls() {
        InetAddressFilter elsewhere = address -> !(address.isLoopbackAddress() || address.isAnyLocalAddress());
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (!(bean instanceof HttpClientSettings settings)) {
                    return bean;
                }
                var own = settings.inetAddressFilter();
                return settings.withInetAddressFilter(own == null ? elsewhere : own.and(elsewhere));
            }
        };
    }
}
