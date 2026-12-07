package example.shop;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Test-only stand-in for the application, so the slice can be tested on its own.
 * Keep it a bare @SpringBootApplication: Spring Modulith's test support looks for exactly this annotation,
 * and an extra @ComponentScan or @Enable... here would undo the slicing of @DataJdbcTest.
 */
@SpringBootApplication
public class CheckoutTestApplication {
}
