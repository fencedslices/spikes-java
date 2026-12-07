package example.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import org.junit.jupiter.api.Test;

/** The slices' jars, as app gets them, hold no test application class or other test code. */
class JarContentsTest {

    @Test
    void checkoutJar() throws Exception {
        assertThat(entries("example.shop.checkout.Checkout")).containsExactlyInAnyOrder(
                "META-INF/MANIFEST.MF",
                "example/shop/checkout/Checkout.class",
                "example/shop/checkout/Order.class",
                "example/shop/checkout/OrderRepository.class",
                "db/migration/checkout/V1__checkout_order.sql");
    }

    @Test
    void paymentJar() throws Exception {
        assertThat(entries("example.shop.payment.PaymentListener")).containsExactlyInAnyOrder(
                "META-INF/MANIFEST.MF",
                "example/shop/payment/Charge.class",
                "example/shop/payment/ChargeRepository.class",
                "example/shop/payment/PaymentListener.class",
                "db/migration/payment/V1__payment_charge.sql");
    }

    /** The files in the jar that holds the class. Skipped where an IDE puts class folders on the class path. */
    private static List<String> entries(String className) throws Exception {
        var location = new File(Class.forName(className).getProtectionDomain().getCodeSource().getLocation().toURI());
        assumeTrue(location.isFile(), "not a jar: " + location);
        try (var jar = new JarFile(location)) {
            return jar.stream().filter(entry -> !entry.isDirectory()).map(JarEntry::getName).toList();
        }
    }
}
