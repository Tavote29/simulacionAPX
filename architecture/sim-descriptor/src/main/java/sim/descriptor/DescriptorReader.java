package sim.descriptor;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Reads a transaction descriptor such as:
 *
 * <pre>{@code
 * <transaction xmlns="http://www.w3schools.com" transactionName="SIMUT001" application="SIMU"
 *              version="01" country="MX" language="ES">
 *   <paramsIn>
 *     <parameter order="1" name="accountId" type="String" length="20" mandatory="1"/>
 *   </paramsIn>
 *   <paramsOut>
 *     <dto order="1" name="account" package="com.bbva.simu.dto.accounts.AccountDTO" artifact="SIMUC001"
 *          mandatory="0"/>
 *   </paramsOut>
 *   <description>Gets an account</description>
 * </transaction>
 * }</pre>
 *
 * <p>The root element and its attributes are those of General, pag. 91. The elements inside {@code paramsIn} and
 * {@code paramsOut} follow the columns of {@code apx show in} (ORDER, NAME, TYPE, LENGTH, MANDATORY, ARTIFACT,
 * PACKAGE; APX CLI, pags. 103-105); their exact XML form is not documented, so this one is the simulator's.</p>
 */
public final class DescriptorReader {

    /** {@code [UUAA]T[CODE]-[VERSION]-[COUNTRY].xml}. */
    public static final Pattern FILE_NAME = Pattern.compile("([A-Z0-9]{4})T(\\d{3})-(\\d{2})-([A-Z]{2})\\.xml");

    private static final Set<String> SIMPLE_TYPES = Set.of("String", "Long", "Double");

    private DescriptorReader() {
    }

    public static TransactionDescriptor read(InputStream in, String fileName) throws DescriptorException {
        Document doc = parse(in, fileName);
        Element root = doc.getDocumentElement();
        if (!"transaction".equals(localName(root))) {
            throw new DescriptorException(fileName + ": the root element must be <transaction>");
        }
        TransactionDescriptor descriptor = new TransactionDescriptor(
                required(root, "transactionName", fileName),
                required(root, "application", fileName),
                required(root, "version", fileName),
                required(root, "country", fileName),
                root.getAttribute("language").isEmpty() ? "ES" : root.getAttribute("language"),
                textOf(root, "description"),
                parameters(root, "paramsIn", fileName),
                parameters(root, "paramsOut", fileName));
        validate(descriptor, fileName);
        return descriptor;
    }

    private static void validate(TransactionDescriptor d, String fileName) throws DescriptorException {
        if (!d.transactionName().matches("[A-Z0-9]{4}T\\d{3}")) {
            throw new DescriptorException(fileName + ": transactionName must be [UUAA]T[CODE], e.g. SIMUT001");
        }
        if (!d.transactionName().startsWith(d.application())) {
            throw new DescriptorException(fileName + ": transactionName must start with the UUAA (" + d.application()
                    + ")");
        }
        if (!d.version().matches("\\d{2}") || !d.country().matches("[A-Z]{2}")) {
            throw new DescriptorException(fileName + ": version must have 2 digits and country 2 capital letters");
        }
        if (fileName != null && !fileName.equals(d.fileName()) && !fileName.endsWith("/" + d.fileName())) {
            throw new DescriptorException(fileName + ": the file must be named " + d.fileName());
        }
        checkUniqueNames(d.paramsIn(), fileName, "paramsIn");
        checkUniqueNames(d.paramsOut(), fileName, "paramsOut");
    }

    private static void checkUniqueNames(List<ParameterDescriptor> params, String fileName, String section)
            throws DescriptorException {
        Set<String> seen = new java.util.HashSet<>();
        for (ParameterDescriptor p : params) {
            if (!seen.add(p.accessorSuffix())) {
                throw new DescriptorException(fileName + ": duplicated parameter in " + section + ": " + p.name());
            }
        }
    }

    private static List<ParameterDescriptor> parameters(Element root, String section, String fileName)
            throws DescriptorException {
        List<ParameterDescriptor> result = new ArrayList<>();
        Element container = child(root, section);
        if (container == null) {
            return result;
        }
        int position = 0;
        for (Element element : children(container)) {
            position++;
            String tag = localName(element);
            String name = required(element, "name", fileName);
            if (!name.matches("[a-zA-Z][a-zA-Z0-9]*")) {
                throw new DescriptorException(fileName + ": invalid parameter name '" + name + "'");
            }
            int order = intAttribute(element, "order", position, fileName);
            boolean mandatory = "1".equals(element.getAttribute("mandatory"))
                    || "true".equalsIgnoreCase(element.getAttribute("mandatory"));
            switch (tag) {
                case "parameter" -> {
                    String type = required(element, "type", fileName);
                    if (!SIMPLE_TYPES.contains(type)) {
                        throw new DescriptorException(fileName + ": parameter " + name + " has type " + type
                                + "; supported types: " + SIMPLE_TYPES);
                    }
                    result.add(new ParameterDescriptor(order, name, ParameterKind.PARAMETER, type,
                            intAttribute(element, "length", 0, fileName), mandatory, null));
                }
                case "dto" -> result.add(new ParameterDescriptor(order, name, ParameterKind.DTO,
                        dtoClass(element, fileName), 0, mandatory, element.getAttribute("artifact")));
                case "list" -> {
                    Element dto = child(element, "dto");
                    if (dto == null) {
                        throw new DescriptorException(fileName + ": list " + name + " must contain a <dto .../>");
                    }
                    result.add(new ParameterDescriptor(order, name, ParameterKind.LIST, dtoClass(dto, fileName), 0,
                            mandatory, dto.getAttribute("artifact")));
                }
                default -> throw new DescriptorException(fileName + ": unknown element <" + tag + "> in " + section);
            }
        }
        result.sort(Comparator.comparingInt(ParameterDescriptor::order));
        return List.copyOf(result);
    }

    private static String dtoClass(Element element, String fileName) throws DescriptorException {
        String className = required(element, "package", fileName);
        if (!className.matches("([a-z][a-z0-9_]*\\.)+[A-Z][A-Za-z0-9_]*")) {
            throw new DescriptorException(fileName + ": package must be the full DTO class name, e.g. "
                    + "com.bbva.simu.dto.accounts.AccountDTO");
        }
        return className;
    }

    // ------------------------------------------------------------------ XML helpers

    private static Document parse(InputStream in, String fileName) throws DescriptorException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler() {
                @Override
                public void fatalError(org.xml.sax.SAXParseException e) throws SAXException {
                    throw e;
                }
            });
            return builder.parse(in);
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new DescriptorException(fileName + ": invalid XML: " + e.getMessage(), e);
        }
    }

    private static String localName(Element element) {
        return element.getLocalName() != null ? element.getLocalName() : element.getTagName();
    }

    private static List<Element> children(Element parent) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i).getNodeType() == Node.ELEMENT_NODE) {
                result.add((Element) nodes.item(i));
            }
        }
        return result;
    }

    private static Element child(Element parent, String name) {
        for (Element element : children(parent)) {
            if (name.equals(localName(element))) {
                return element;
            }
        }
        return null;
    }

    private static String textOf(Element parent, String name) {
        Element element = child(parent, name);
        return element == null ? "" : element.getTextContent().trim();
    }

    private static String required(Element element, String attribute, String fileName) throws DescriptorException {
        String value = element.getAttribute(attribute).trim();
        if (value.isEmpty()) {
            throw new DescriptorException(fileName + ": <" + localName(element) + "> needs the attribute "
                    + attribute);
        }
        return value;
    }

    private static int intAttribute(Element element, String attribute, int defaultValue, String fileName)
            throws DescriptorException {
        String value = element.getAttribute(attribute).trim();
        if (value.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new DescriptorException(fileName + ": attribute " + attribute + " must be a number: " + value, e);
        }
    }
}
