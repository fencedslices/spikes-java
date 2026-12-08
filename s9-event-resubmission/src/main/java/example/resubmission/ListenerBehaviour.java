package example.resubmission;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/** What the listener does for each event, set from outside, and how often it was called. */
@Component
public class ListenerBehaviour {

    public enum Mode { SUCCEED, THROW, HANG }

    private final Map<UUID, Mode> modes = new ConcurrentHashMap<>();
    private final Map<UUID, AtomicInteger> calls = new ConcurrentHashMap<>();

    public void set(UUID eventId, Mode mode) {
        modes.put(eventId, mode);
    }

    public int calls(UUID eventId) {
        return calls.getOrDefault(eventId, new AtomicInteger()).get();
    }

    /** Ends every hang: the hanging calls go on as if they had succeeded. */
    public void releaseHangs() {
        modes.replaceAll((id, mode) -> mode == Mode.HANG ? Mode.SUCCEED : mode);
    }

    void apply(UUID eventId) throws InterruptedException {
        calls.computeIfAbsent(eventId, id -> new AtomicInteger()).incrementAndGet();
        while (modes.get(eventId) == Mode.HANG) {
            Thread.sleep(100);
        }
        if (modes.get(eventId) == Mode.THROW) {
            throw new IllegalStateException("Listener fails for " + eventId);
        }
    }
}
