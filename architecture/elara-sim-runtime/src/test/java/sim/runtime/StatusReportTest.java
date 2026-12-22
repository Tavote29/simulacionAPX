package sim.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.osgi.framework.Bundle;

import sim.runtime.spring.ExtenderState;

class StatusReportTest {

    @Test
    void stateNamesCoverEveryOsgiState() {
        assertEquals("ACTIVE", StatusReport.stateName(Bundle.ACTIVE));
        assertEquals("RESOLVED", StatusReport.stateName(Bundle.RESOLVED));
        assertEquals("INSTALLED", StatusReport.stateName(Bundle.INSTALLED));
        assertEquals("STARTING", StatusReport.stateName(Bundle.STARTING));
        assertEquals("STOPPING", StatusReport.stateName(Bundle.STOPPING));
        assertEquals("UNINSTALLED", StatusReport.stateName(Bundle.UNINSTALLED));
        assertEquals("UNKNOWN(99)", StatusReport.stateName(99));
    }

    @Test
    void jsonListsBundlesContextsAndRuntimeLabel() {
        ExtenderState state = new ExtenderState();
        state.started("SIMUR001IMPL", List.of("com.bbva.simu.lib.r001.SIMUR001"));
        state.failed("SIMUR002IMPL", "boom");
        String json = StatusReport.toJson(List.of(
                new StatusReport.BundleInfo(0, "org.apache.felix.framework", "7.0.5", "ACTIVE", 10L),
                new StatusReport.BundleInfo(7, null, "0.0.0", "RESOLVED", 20L)), state.snapshot(), Map.of());
        assertTrue(json.startsWith("{\"runtime\":\"" + StatusReport.RUNTIME_LABEL + "\""));
        assertTrue(json.contains("{\"id\":0,\"symbolicName\":\"org.apache.felix.framework\",\"version\":\"7.0.5\","
                + "\"state\":\"ACTIVE\",\"lastModified\":10}"));
        assertTrue(json.contains("\"symbolicName\":null"));
        assertTrue(json.contains("\"SIMUR001IMPL\":{\"state\":\"STARTED\",\"services\":[\"com.bbva.simu.lib.r001.SIMUR001\"]}"));
        assertTrue(json.contains("\"SIMUR002IMPL\":{\"state\":\"FAILED\",\"error\":\"boom\""));
    }
}
