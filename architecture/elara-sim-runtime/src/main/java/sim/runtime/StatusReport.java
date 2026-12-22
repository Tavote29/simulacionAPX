package sim.runtime;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.osgi.framework.Bundle;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import sim.runtime.channel.RegisteredTransaction;
import sim.runtime.spring.ExtenderState;

/**
 * Builds the {@code /system/status} document. Kept free of servlet and framework state so it can be unit tested.
 */
final class StatusReport {

    /**
     * Free text shown by {@code /system/status}. Change it and run {@code sim deploy --module elara-sim-runtime}
     * to see a hot deploy without restarting Felix; {@code sim rollback} brings the previous text back.
     */
    static final String RUNTIME_LABEL = "simulador APX";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private StatusReport() {
    }

    /** Immutable view of one bundle. */
    record BundleInfo(long id, String symbolicName, String version, String state, long lastModified) {
    }

    static List<BundleInfo> snapshot(Bundle[] bundles) {
        List<BundleInfo> result = new ArrayList<>();
        for (Bundle bundle : bundles) {
            result.add(new BundleInfo(bundle.getBundleId(), bundle.getSymbolicName(),
                    String.valueOf(bundle.getVersion()), stateName(bundle.getState()), bundle.getLastModified()));
        }
        return result;
    }

    static String stateName(int state) {
        switch (state) {
            case Bundle.UNINSTALLED:
                return "UNINSTALLED";
            case Bundle.INSTALLED:
                return "INSTALLED";
            case Bundle.RESOLVED:
                return "RESOLVED";
            case Bundle.STARTING:
                return "STARTING";
            case Bundle.STOPPING:
                return "STOPPING";
            case Bundle.ACTIVE:
                return "ACTIVE";
            default:
                return "UNKNOWN(" + state + ")";
        }
    }

    static String toJson(List<BundleInfo> bundles, Map<String, ExtenderState.Entry> springContexts,
                         Map<String, RegisteredTransaction> transactions) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("runtime", RUNTIME_LABEL);
        ArrayNode bundleArray = root.putArray("bundles");
        for (BundleInfo b : bundles) {
            bundleArray.addObject()
                    .put("id", b.id())
                    .put("symbolicName", b.symbolicName())
                    .put("version", b.version())
                    .put("state", b.state())
                    .put("lastModified", b.lastModified());
        }
        ObjectNode contexts = root.putObject("springContexts");
        springContexts.forEach((name, entry) -> {
            ObjectNode node = contexts.putObject(name);
            node.put("state", entry.state());
            if (!entry.detail().isEmpty()) {
                node.put("error", entry.detail());
            }
            ArrayNode services = node.putArray("services");
            entry.services().forEach(services::add);
        });
        ObjectNode transactionNode = root.putObject("transactions");
        transactions.forEach((bundle, entry) -> {
            ObjectNode node = transactionNode.putObject(bundle);
            if (entry.usable()) {
                node.put("state", "REGISTERED");
                node.put("key", entry.descriptor().key());
                node.put("class", entry.type().getName());
            } else {
                node.put("state", "FAILED");
                node.put("error", entry.error());
            }
        });
        return root.toString();
    }
}
