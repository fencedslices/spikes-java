package example.list;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class ListApplication {

    public static void main(String[] args) {
        SpringApplication.run(ListApplication.class, args);
    }

    /** The one clock: Modulith dates each publication with it, and a caller of caughtUpTo takes its time from it. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
