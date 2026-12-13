package example.shop.audit;

import example.shop.checkout.events.OrderPlaced;

/** Uses checkout's event although its slice allows no dependency. */
class AuditLog {

    void on(OrderPlaced event) {
    }
}
