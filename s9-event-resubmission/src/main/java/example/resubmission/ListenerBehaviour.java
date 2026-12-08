package example.resubmission;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** What the listener does for each event, set from outside, and how often it was called. */
@Component
public class ListenerBehaviour {

    /** HOLD_AFTER_COMMIT: the first call writes its effect, commits, then waits until released. */
    public enum Mode { SUCCEED, THROW, HANG, HOLD_AFTER_COMMIT }

    private final Map<UUID, Mode> modes = new ConcurrentHashMap<>();
    private final Map<UUID, AtomicInteger> calls = new ConcurrentHashMap<>();
    private final Map<UUID, AtomicInteger> duplicates = new ConcurrentHashMap<>();

    public void set(UUID eventId, Mode mode) {
        modes.put(eventId, mode);
    }

    public int calls(UUID eventId) {
        return calls.getOrDefault(eventId, new AtomicInteger()).get();
    }

    /** Calls whose effect insert found the event's row already there. */
    public int duplicates(UUID eventId) {
        return duplicates.getOrDefault(eventId, new AtomicInteger()).get();
    }

    /** Ends every hang and hold: the waiting calls go on as if they had succeeded. */
    public void releaseHangs() {
        modes.replaceAll((id, mode) -> mode == Mode.HANG || mode == Mode.HOLD_AFTER_COMMIT ? Mode.SUCCEED : mode);
    }

    void apply(UUID eventId) {
        calls.computeIfAbsent(eventId, id -> new AtomicInteger()).incrementAndGet();
        waitWhile(eventId, Mode.HANG);
        if (modes.get(eventId) == Mode.THROW) {
            throw new IllegalStateException("Listener fails for " + eventId);
        }
    }

    void effectWritten(UUID eventId, boolean inserted) {
        if (!inserted) {
            duplicates.computeIfAbsent(eventId, id -> new AtomicInteger()).incrementAndGet();
        }
        if (modes.get(eventId) == Mode.HOLD_AFTER_COMMIT && calls(eventId) == 1) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    waitWhile(eventId, Mode.HOLD_AFTER_COMMIT);
                }
            });
        }
    }

    /** Waits, without giving in to an interrupt: a stuck call does not end when its application stops. */
    private void waitWhile(UUID eventId, Mode mode) {
        while (modes.get(eventId) == mode) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                // keep waiting
            }
        }
    }
}
