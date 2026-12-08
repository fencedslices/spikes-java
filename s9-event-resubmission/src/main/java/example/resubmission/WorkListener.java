package example.resubmission;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
class WorkListener {

    private final ListenerBehaviour behaviour;

    WorkListener(ListenerBehaviour behaviour) {
        this.behaviour = behaviour;
    }

    @ApplicationModuleListener
    void on(WorkRequested event) throws InterruptedException {
        behaviour.apply(event.id());
    }
}
