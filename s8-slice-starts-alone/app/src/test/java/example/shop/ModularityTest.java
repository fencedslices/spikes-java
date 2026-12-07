package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Collections;
import java.util.jar.JarFile;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.util.ClassUtils;

/** Cross-slice: the real application's modules, and nothing from the slices' tests on its class path. */
class ModularityTest {

    @Test
    void verifies() {
        var modules = ApplicationModules.of(ShopApplication.class);
        assertThat(modules.stream().map(ApplicationModule::getIdentifier).map(Object::toString))
                .containsExactlyInAnyOrder("checkout", "payment");
        assertThat(ClassUtils.isPresent("example.shop.TestCheckoutApplication", null)).isFalse();
        assertThat(ClassUtils.isPresent("example.shop.TestPaymentApplication", null)).isFalse();
        modules.verify();
    }

    @Test
    void thePackagedApplicationCarriesSharedSchema() throws IOException {
        try (var jar = new JarFile(System.getProperty("app.jar"))) {
            assertThat(jar.getEntry("BOOT-INF/lib/shared-schema.jar")).isNotNull();
        }
    }

    @Test
    void onlyTheApplicationsOwnApplicationFiles() throws IOException {
        var loader = getClass().getClassLoader();
        var found = Stream.of("application.yml", "application.yaml", "application.properties")
                .flatMap(name -> {
                    try {
                        return Collections.list(loader.getResources(name)).stream();
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .map(Object::toString)
                .toList();
        System.out.println("application files on app's test class path: " + found);
        assertThat(found).singleElement().asString().contains("/app/build/resources/main/application.yml");
    }
}
