package example.retention;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/** Counts each slice's listener calls per event, and makes a call throw when told to. */
@Component
public class Deliveries {

    private final Map<String, AtomicInteger> calls = new ConcurrentHashMap<>();
    private final Set<String> failing = ConcurrentHashMap.newKeySet();

    public void fail(String slice, UUID id) {
        failing.add(slice + id);
    }

    public void succeed(String slice, UUID id) {
        failing.remove(slice + id);
    }

    public int calls(String slice, UUID id) {
        return calls.getOrDefault(slice + id, new AtomicInteger()).get();
    }

    public void deliver(String slice, UUID id) {
        calls.computeIfAbsent(slice + id, key -> new AtomicInteger()).incrementAndGet();
        if (failing.contains(slice + id)) {
            throw new IllegalStateException(slice + " fails for " + id);
        }
    }
}
