package sim.runtime.spring;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** What the Spring XML extender did with each bundle; shown by {@code /system/status}. */
public final class ExtenderState {

    /** State of the Spring context of one bundle. */
    public record Entry(String state, String detail, List<String> services) {
    }

    private final Map<String, Entry> entries = new TreeMap<>();

    public synchronized void started(String bundle, List<String> services) {
        entries.put(bundle, new Entry("STARTED", "", List.copyOf(services)));
    }

    public synchronized void failed(String bundle, String error) {
        entries.put(bundle, new Entry("FAILED", error, List.of()));
    }

    public synchronized void removed(String bundle) {
        entries.remove(bundle);
    }

    public synchronized Map<String, Entry> snapshot() {
        return new TreeMap<>(entries);
    }
}
