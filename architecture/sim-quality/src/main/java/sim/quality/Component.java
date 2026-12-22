package sim.quality;

import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The component being built, deduced from the folder name (= artifactId, APX naming):
 * {@code SIMUC001} DTO, {@code SIMUR001} library interface, {@code SIMUR001IMPL} library implementation,
 * {@code SIMUT001-01-MX} transaction.
 */
public record Component(String name, Type type, String uuaa, String code) {

    /** Kind of APX component. */
    public enum Type { DTO, LIBRARY, LIBRARY_IMPL, TRANSACTION, UNKNOWN }

    private static final Pattern NAME = Pattern.compile(
            "([A-Z0-9]{4})(?:(C)(\\d{3})|(R)(\\d{3})(IMPL)?|(T)(\\d{3})-\\d{2}-[A-Z]{2})");

    public static Component current() {
        String override = System.getProperty("sim.component");
        String name = override != null ? override : Path.of(System.getProperty("user.dir")).getFileName().toString();
        return of(name);
    }

    public static Component of(String name) {
        Matcher m = NAME.matcher(name);
        if (!m.matches()) {
            return new Component(name, Type.UNKNOWN, "", "");
        }
        String uuaa = m.group(1).toLowerCase(Locale.ROOT);
        if (m.group(2) != null) {
            return new Component(name, Type.DTO, uuaa, m.group(3));
        }
        if (m.group(4) != null) {
            return new Component(name, m.group(6) != null ? Type.LIBRARY_IMPL : Type.LIBRARY, uuaa, m.group(5));
        }
        return new Component(name, Type.TRANSACTION, uuaa, m.group(8));
    }

    /** {@code com.bbva.simu} */
    public String rootPackage() {
        return "com.bbva." + uuaa;
    }

    /** {@code com.bbva.simu.lib.r001} */
    public String libraryPackage() {
        return rootPackage() + ".lib.r" + code;
    }
}
