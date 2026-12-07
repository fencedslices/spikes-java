package example.shop.checkout;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Checkout's own settings, under its own prefix, with the default in code. */
@ConfigurationProperties("shop.checkout")
public record CheckoutProperties(@DefaultValue("50") int maxItems) {
}
