package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

/** Cross-slice: the real application's modules. */
class ModularityTest {

    @Test
    void verifies() {
        var modules = ApplicationModules.of(ShopApplication.class);
        assertThat(modules.stream().map(ApplicationModule::getIdentifier).map(Object::toString))
                .containsExactlyInAnyOrder("checkout", "payment");
        modules.verify();
    }
}
