package example.shop.journey;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.context.annotation.Configuration;

/** Counts the application contexts that import it, so tests can check that they share one. */
@Configuration(proxyBeanMethods = false)
public class ContextCounter {

    private static final AtomicInteger CREATED = new AtomicInteger();

    ContextCounter() {
        CREATED.incrementAndGet();
    }

    public static int contextsCreated() {
        return CREATED.get();
    }
}
