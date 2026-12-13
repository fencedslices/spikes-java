package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.Test;

/**
 * Runs Gradle with TestKit on a copy of this build (made by the copyFenceFixture task): payment
 * compiles with checkout's events, and fails to compile once it imports a class from checkout's
 * implementation module.
 */
class PaymentCompileFenceTest {

    private final Path fixture = Path.of(System.getProperty("fence.fixture"));

    @Test
    void paymentCannotImportCheckoutsImplementation() throws Exception {
        var gradle = GradleRunner.create().withProjectDir(fixture.toFile())
                .withTestKitDir(Path.of(System.getProperty("fence.testkit")).toFile()).withArguments(":payment:compileJava");
        assertThat(gradle.build().getOutput()).contains("BUILD SUCCESSFUL");

        Files.writeString(fixture.resolve("payment/src/main/java/example/shop/payment/UsesCheckout.java"), """
                package example.shop.payment;

                import example.shop.checkout.Checkout;

                class UsesCheckout {
                    Checkout checkout;
                }
                """);
        var output = gradle.buildAndFail().getOutput();
        System.out.println(output);
        assertThat(output).contains("UsesCheckout.java:3: error: package example.shop.checkout does not exist", "import example.shop.checkout.Checkout;");
    }
}
