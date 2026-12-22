package sim.runtime;

import java.nio.file.Path;

/**
 * Folders of the simulator. {@code sim start} passes {@code -Dsimu.home=<repository root>}.
 */
public final class RuntimeHome {

    private RuntimeHome() {
    }

    public static Path home() {
        return Path.of(System.getProperty("simu.home", ".")).toAbsolutePath().normalize();
    }

    /** {@code config/}: application properties, error table and database scripts. */
    public static Path config() {
        return Path.of(System.getProperty("simu.config.path", home().resolve("config").toString()));
    }

    /** {@code runtime/data/}: H2 database files. */
    public static Path data() {
        return Path.of(System.getProperty("simu.data.path", home().resolve("runtime").resolve("data").toString()));
    }
}
