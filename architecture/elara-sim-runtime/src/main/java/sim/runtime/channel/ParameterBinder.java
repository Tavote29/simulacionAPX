package sim.runtime.channel;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bbva.elara.domain.transaction.Severity;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import sim.descriptor.ParameterDescriptor;
import sim.descriptor.ParameterKind;
import sim.descriptor.TransactionDescriptor;

/**
 * Turns the JSON body into Java objects and back, validating them against the descriptor, as the APX architecture
 * does (General, pag. 91).
 */
public final class ParameterBinder {

    private static final Logger LOGGER = LoggerFactory.getLogger(ParameterBinder.class);

    private ParameterBinder() {
    }

    /** Input parameters for {@code getParameter}, or the rejection the architecture answers with. */
    public static Map<String, Object> bindInput(TransactionDescriptor descriptor, JsonNode body, ClassLoader loader,
                                                ObjectMapper mapper) throws ArchitectureRejection {
        Map<String, Object> values = new LinkedHashMap<>();
        for (ParameterDescriptor p : descriptor.paramsIn()) {
            JsonNode node = body.get(p.name());
            if (node == null || node.isNull()) {
                if (p.mandatory()) {
                    throw new ArchitectureRejection(Severity.ENR, "ARQ00000004", p.name());
                }
                continue;
            }
            values.put(p.name(), convert(p, node, loader, mapper));
        }
        for (Iterator<String> it = body.fieldNames(); it.hasNext();) {
            String field = it.next();
            if (descriptor.paramsIn().stream().noneMatch(p -> p.name().equals(field))) {
                LOGGER.warn("{}: the field '{}' of the body is not an input parameter of the descriptor; ignored",
                        descriptor.key(), field);
            }
        }
        return values;
    }

    private static Object convert(ParameterDescriptor p, JsonNode node, ClassLoader loader, ObjectMapper mapper)
            throws ArchitectureRejection {
        switch (p.kind()) {
            case PARAMETER:
                return simple(p, node);
            case DTO:
                return dto(p, node, loadClass(p, loader), mapper);
            case LIST:
                if (!node.isArray()) {
                    throw new ArchitectureRejection(Severity.ENR, "ARQ00000006", p.name(), "List<"
                            + p.javaType() + ">", "se esperaba un arreglo JSON");
                }
                Class<?> type = loadClass(p, loader);
                List<Object> list = new ArrayList<>();
                for (JsonNode element : node) {
                    list.add(dto(p, element, type, mapper));
                }
                return list;
            default:
                throw new IllegalStateException("Unknown kind " + p.kind());
        }
    }

    private static Object simple(ParameterDescriptor p, JsonNode node) throws ArchitectureRejection {
        switch (p.type()) {
            case "String":
                if (!node.isTextual()) {
                    throw new ArchitectureRejection(Severity.ENR, "ARQ00000006", p.name(), "String",
                            "se recibio " + node.getNodeType());
                }
                String text = node.textValue();
                if (p.length() > 0 && text.length() > p.length()) {
                    throw new ArchitectureRejection(Severity.ENR, "ARQ00000005", p.name(), p.length());
                }
                return text;
            case "Long":
                if (!node.isIntegralNumber() || !node.canConvertToLong()) {
                    throw new ArchitectureRejection(Severity.ENR, "ARQ00000006", p.name(), "Long",
                            "se recibio " + node);
                }
                return node.longValue();
            case "Double":
                if (!node.isNumber()) {
                    throw new ArchitectureRejection(Severity.ENR, "ARQ00000006", p.name(), "Double",
                            "se recibio " + node);
                }
                return node.doubleValue();
            default:
                throw new IllegalStateException("Unknown type " + p.type());
        }
    }

    private static Object dto(ParameterDescriptor p, JsonNode node, Class<?> type, ObjectMapper mapper)
            throws ArchitectureRejection {
        if (!node.isObject()) {
            throw new ArchitectureRejection(Severity.ENR, "ARQ00000006", p.name(), type.getSimpleName(),
                    "se esperaba un objeto JSON");
        }
        try {
            return mapper.treeToValue(node, type);
        } catch (JsonProcessingException e) {
            throw new ArchitectureRejection(Severity.ENR, "ARQ00000006", p.name(), type.getSimpleName(),
                    e.getOriginalMessage());
        } catch (IllegalArgumentException e) {
            throw new ArchitectureRejection(Severity.ENR, "ARQ00000006", p.name(), type.getSimpleName(),
                    e.getMessage());
        }
    }

    private static Class<?> loadClass(ParameterDescriptor p, ClassLoader loader) {
        try {
            return Class.forName(p.type(), false, loader);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("DTO class " + p.type() + " not visible from the transaction bundle: "
                    + "is " + p.artifact() + " deployed and imported?", e);
        }
    }

    /** {@code data} object of the response: the output parameters declared in the descriptor. */
    public static ObjectNode bindOutput(TransactionDescriptor descriptor, Map<String, Object> outputs,
                                        ObjectMapper mapper) {
        ObjectNode data = mapper.createObjectNode();
        for (ParameterDescriptor p : descriptor.paramsOut()) {
            Object value = outputs.get(p.name());
            if (value != null) {
                data.set(p.name(), mapper.valueToTree(value));
            }
        }
        for (String name : outputs.keySet()) {
            if (descriptor.paramsOut().stream().noneMatch(p -> p.name().equals(name))) {
                LOGGER.warn("{}: addParameter(\"{}\") is not an output parameter of the descriptor; it is not "
                        + "sent", descriptor.key(), name);
            }
        }
        return data;
    }

    static boolean isList(ParameterDescriptor p) {
        return p.kind() == ParameterKind.LIST;
    }
}
