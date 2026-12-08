package example.shop.checkout.cleanupfailure;

import example.shop.checkout.OrderPlaced;
import org.springframework.modulith.events.ApplicationModuleListener;

/** A listener that always throws, so its publication of every OrderPlaced stays incomplete. Not a component: only imported. */
class ThrowingListener {

    @ApplicationModuleListener
    void on(OrderPlaced event) {
        throw new IllegalStateException("This listener always fails");
    }
}
