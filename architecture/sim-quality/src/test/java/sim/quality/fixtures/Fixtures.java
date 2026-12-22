package sim.quality.fixtures;

import java.util.List;
import java.util.Map;

/** Sample code for the rule tests: what the rules must accept and reject. */
public final class Fixtures {

    private Fixtures() {
    }

    /** DTO-like class outside a dto package: not allowed in a library signature. */
    public static class Plain {
    }

    /** Library-like interface with allowed and forbidden signatures. */
    public interface Signatures {
        List<String> executeAllowedList();

        Map<String, Object> executeForbiddenMap();

        String executeAllowedMapParameter(Map<String, Object> filters);

        Plain executeForbiddenPlain();
    }

    public static int catchesNumberFormat(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @SuppressWarnings("PMD")
    public static int catchesException(String text) {
        try {
            return Integer.parseInt(text);
        } catch (Exception e) {
            return 0;
        }
    }
}
