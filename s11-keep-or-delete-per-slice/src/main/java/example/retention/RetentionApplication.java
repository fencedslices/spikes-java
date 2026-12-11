package example.retention;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Its @EnableScheduling runs the purge and Spring Modulith's staleness check; Moments are off. */
@SpringBootApplication
@EnableScheduling
public class RetentionApplication {

    public static void main(String[] args) {
        SpringApplication.run(RetentionApplication.class, args);
    }
}
