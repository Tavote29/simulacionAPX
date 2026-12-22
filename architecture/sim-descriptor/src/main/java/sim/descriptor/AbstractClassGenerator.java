package sim.descriptor;

import java.util.TreeSet;

/**
 * Generates {@code Abstract[UUAA]T[CODE][VERSION][COUNTRY]Transaction} from the descriptor, the way the APX CLI does
 * when parameters are added (Arquitectura, pags. 165-166): one getter per input parameter over
 * {@code getParameter} and one setter per output parameter over {@code addParameter}.
 */
public final class AbstractClassGenerator {

    private AbstractClassGenerator() {
    }

    public static String generate(TransactionDescriptor d) {
        TreeSet<String> imports = new TreeSet<>();
        imports.add("com.bbva.elara.transaction.AbstractTransaction");
        for (ParameterDescriptor p : d.paramsIn()) {
            addImports(p, imports);
        }
        for (ParameterDescriptor p : d.paramsOut()) {
            addImports(p, imports);
        }

        StringBuilder sb = new StringBuilder(1024);
        sb.append("package ").append(d.javaPackage()).append(";\n\n");
        for (String imp : imports) {
            sb.append("import ").append(imp).append(";\n");
        }
        sb.append("\n/**\n")
          .append(" * In this class, the input and output data is defined automatically through the setters and getters.\n")
          .append(" * GENERATED from ").append(d.fileName()).append(" by sim-maven-plugin: do not modify it.\n")
          .append(" */\n")
          .append("public abstract class ").append(d.abstractClassName()).append(" extends AbstractTransaction {\n\n")
          .append("    public ").append(d.abstractClassName()).append("() {\n    }\n");
        for (ParameterDescriptor p : d.paramsIn()) {
            sb.append("\n    /**\n     * Return value for input parameter ").append(p.name()).append("\n     */\n");
            if (p.kind() == ParameterKind.LIST) {
                sb.append("    @SuppressWarnings(\"unchecked\")\n");
            }
            sb.append("    protected ").append(p.javaType()).append(" get").append(p.accessorSuffix()).append("() {\n")
              .append("        return (").append(p.javaType()).append(") this.getParameter(\"").append(p.name())
              .append("\");\n    }\n");
        }
        for (ParameterDescriptor p : d.paramsOut()) {
            sb.append("\n    /**\n     * Set value for ").append(p.javaType()).append(" output parameter ")
              .append(p.name()).append("\n     */\n")
              .append("    protected void set").append(p.accessorSuffix()).append("(final ").append(p.javaType())
              .append(" field) {\n")
              .append("        this.addParameter(\"").append(p.name()).append("\", field);\n    }\n");
        }
        return sb.append("}\n").toString();
    }

    private static void addImports(ParameterDescriptor p, TreeSet<String> imports) {
        if (p.kind() != ParameterKind.PARAMETER) {
            imports.add(p.type());
        }
        if (p.kind() == ParameterKind.LIST) {
            imports.add("java.util.List");
        }
    }
}
