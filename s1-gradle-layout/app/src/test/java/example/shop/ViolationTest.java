package example.shop;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.Violations;

class ViolationTest {

    @Test
    void verifyFailsWhenPaymentUsesCheckoutInternals() {
        // Import test classes too, so the test-only PaymentUsingCheckoutInternals is analysed.
        ApplicationModules modules = ApplicationModules.of(ShopApplication.class, location -> true);

        assertThatExceptionOfType(Violations.class)
                .isThrownBy(modules::verify)
                .satisfies(violations -> System.out.println("Reported: " + violations.getMessage()))
                .withMessageContaining("checkout.internal.CartTotals");
    }
}
