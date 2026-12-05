package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

class ModulesTest {

    private final ApplicationModules modules = ApplicationModules.of(ShopApplication.class);

    @Test
    void seesAllThreeSlicesAndVerifies() {
        modules.forEach(module -> System.out.println("Detected module: " + module.getIdentifier()));
        assertThat(modules.stream().map(ApplicationModule::getIdentifier).map(Object::toString))
                .containsExactlyInAnyOrder("checkout", "payment", "shipping");
        modules.verify();
    }
}
