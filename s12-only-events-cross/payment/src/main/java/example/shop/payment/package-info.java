/** Payment may use checkout's events and nothing else of checkout. */
@ApplicationModule(allowedDependencies = "checkout :: events")
package example.shop.payment;

import org.springframework.modulith.ApplicationModule;
