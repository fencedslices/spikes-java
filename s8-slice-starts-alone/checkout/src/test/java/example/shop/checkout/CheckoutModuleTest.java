package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import example.shop.TestCheckoutApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.test.ApplicationModuleTest;

/** Checkout alone: its modules, its imported configuration and its own settings. */
@ApplicationModuleTest
class CheckoutModuleTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    CheckoutProperties properties;

    @Test
    void detectsOnlyCheckout() {
        var modules = ApplicationModules.of(TestCheckoutApplication.class);
        assertThat(modules.stream().map(module -> module.getIdentifier().toString())).containsExactly("checkout");
        modules.verify();
    }

    @Test
    void theImportedFileOverridesTheImportingDocument() {
        assertThat(jdbc.getMaxRows()).isEqualTo(500);
        assertThat(properties.maxItems()).isEqualTo(50);
    }
}
