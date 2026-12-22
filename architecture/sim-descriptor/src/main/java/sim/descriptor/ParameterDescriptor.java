package sim.descriptor;

import java.util.Locale;

/**
 * One input or output parameter of a transaction.
 *
 * @param order     position in the descriptor
 * @param name      name in the JSON body and in {@code getParameter}/{@code addParameter}
 * @param kind      parameter, dto or list
 * @param type      for {@link ParameterKind#PARAMETER}: String, Long or Double; otherwise the DTO class name
 * @param length    maximum length of a String (0 = no limit)
 * @param mandatory whether the architecture rejects the request when it is missing
 * @param artifact  DTO project that contains the class (for example SIMUC001), or null
 */
public record ParameterDescriptor(int order, String name, ParameterKind kind, String type, int length,
                                  boolean mandatory, String artifact) {

    /**
     * Name of the generated accessor suffix. The APX CLI capitalises the first letter and lower-cases the rest:
     * {@code customerIn} becomes {@code getCustomerin()} and {@code customerList} becomes {@code setCustomerlist}
     * (Arquitectura, pag. 166). The simulator keeps that behaviour so the code looks like the bank's.
     */
    public String accessorSuffix() {
        return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    /** Simple Java type used in the generated abstract class. */
    public String javaType() {
        String simple = type.substring(type.lastIndexOf('.') + 1);
        return kind == ParameterKind.LIST ? "List<" + simple + ">" : simple;
    }
}
