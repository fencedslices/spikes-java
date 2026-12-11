package example.retention.mailing;

import example.retention.Deliveries;
import example.retention.ordering.OrderPlaced;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class MailingListener {

    private final Deliveries deliveries;

    MailingListener(Deliveries deliveries) {
        this.deliveries = deliveries;
    }

    @ApplicationModuleListener
    void on(OrderPlaced event) {
        deliveries.deliver("mailing", event.orderId());
    }
}
