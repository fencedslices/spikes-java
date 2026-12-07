package example.shop;

import example.sharedschema.TestDatabase;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Test-only application for checkout alone: tests use it, and runAlone or bootTestRun start it.
 * Keep it a bare @SpringBootApplication; the PostgreSQL container comes in through @Import.
 */
@SpringBootApplication
@Import(TestDatabase.class)
public class TestCheckoutApplication {

    public static void main(String[] args) {
        SpringApplication.run(TestCheckoutApplication.class, args);
    }
}
