package sim.runtime.channel;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** HTTP request reduced to what the channel needs: headers (case insensitive) and body. */
public record ChannelRequest(Map<String, String> headers, String body) {

    public ChannelRequest {
        TreeMap<String, String> normalized = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.forEach((k, v) -> normalized.put(k.toLowerCase(Locale.ROOT), v));
        headers = normalized;
    }

    public String header(String name) {
        String value = headers.get(name);
        return value == null || value.isBlank() ? null : value.trim();
    }
}
