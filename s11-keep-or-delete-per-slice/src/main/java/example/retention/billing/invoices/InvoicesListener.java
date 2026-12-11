package example.retention.billing.invoices;

import example.retention.Deliveries;
import example.retention.ordering.OrderPlaced;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class InvoicesListener {

    private final Deliveries deliveries;

    InvoicesListener(Deliveries deliveries) {
        this.deliveries = deliveries;
    }

    @ApplicationModuleListener
    void on(OrderPlaced event) {
        deliveries.deliver("billing.invoices", event.orderId());
    }
}
