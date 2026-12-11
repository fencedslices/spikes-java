package example.retention.billing;

import example.retention.Deliveries;
import example.retention.ordering.OrderPlaced;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class BillingListener {

    private final Deliveries deliveries;

    BillingListener(Deliveries deliveries) {
        this.deliveries = deliveries;
    }

    @ApplicationModuleListener
    void on(OrderPlaced event) {
        deliveries.deliver("billing", event.orderId());
    }
}
