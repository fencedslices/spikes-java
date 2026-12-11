package example.retention;

import example.retention.ordering.OrderPlaced;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** A listener whose id is set by hand, so the id names no class and no module. */
@Component
@ConditionalOnBooleanProperty("test.custom-id-listener")
class CustomIdListener {

    static final String ID = "custom-audit";

    @ApplicationModuleListener(id = ID)
    void on(OrderPlaced event) {
    }
}
