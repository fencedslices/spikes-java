package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import example.shop.checkout.OrderPlaced;
import example.shop.checkout.internal.Checkout;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(ShopApplication.class);

    @Test
    void checkoutApiAndCheckoutJarsFormOneModule() {
        modules.forEach(System.out::println);

        assertThat(modules.stream().map(ApplicationModule::getIdentifier).map(Object::toString))
                .containsExactlyInAnyOrder("checkout", "payment");

        var checkout = modules.getModuleByName("checkout").orElseThrow();
        assertThat(checkout.contains(OrderPlaced.class)).as("generated type from checkout-api.jar").isTrue();
        assertThat(checkout.contains(Checkout.class)).as("internal type from checkout.jar").isTrue();
        assertThat(checkout.isExposed(checkout.getType(OrderPlaced.class.getName()).orElseThrow())).isTrue();
        assertThat(checkout.isExposed(checkout.getType(Checkout.class.getName()).orElseThrow())).isFalse();

        assertThat(jarOf(OrderPlaced.class)).endsWith("checkout-api.jar");
        assertThat(jarOf(Checkout.class)).endsWith("checkout.jar");

        var payment = modules.getModuleByName("payment").orElseThrow();
        assertThat(payment.getDirectDependencies(modules).contains(checkout)).isTrue();
    }

    private static String jarOf(Class<?> type) {
        return type.getProtectionDomain().getCodeSource().getLocation().getPath();
    }

    @Test
    void verifies() {
        modules.verify();
    }
}
