package sim.runtime.channel;

import java.util.Map;

/** Response of the channel: HTTP status, headers and JSON body. */
public record ChannelResponse(int status, Map<String, String> headers, String body) {
}
