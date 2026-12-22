package sim.quality;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ComponentTest {

    @Test
    public void recognisesApxComponentNames() {
        assertEquals(Component.Type.DTO, Component.of("SIMUC001").type());
        assertEquals(Component.Type.LIBRARY, Component.of("SIMUR001").type());
        assertEquals(Component.Type.LIBRARY_IMPL, Component.of("SIMUR001IMPL").type());
        assertEquals(Component.Type.TRANSACTION, Component.of("SIMUT001-01-MX").type());
        assertEquals(Component.Type.UNKNOWN, Component.of("elara-sim-api").type());
        assertEquals("com.bbva.simu.lib.r001", Component.of("SIMUR001IMPL").libraryPackage());
        assertEquals("001", Component.of("SIMUT001-01-MX").code());
    }
}
