package sim.runtime.spring;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.xml.BeanDefinitionParser;
import org.springframework.beans.factory.xml.NamespaceHandlerSupport;
import org.springframework.beans.factory.xml.ParserContext;
import org.w3c.dom.Element;

/**
 * Handler of the {@code http://www.springframework.org/schema/osgi} namespace used by the library XML files of APX
 * ({@code UUAARnnn-arc-osgi.xml} and {@code UUAARnnn-app-osgi.xml}, General pags. 39-40). Supports
 * {@code <osgi:reference>} (id, interface, bean-name, filter, timeout) and {@code <osgi:service>} (id, ref,
 * interface).
 */
public class OsgiNamespaceHandler extends NamespaceHandlerSupport {

    public static final String NAMESPACE = "http://www.springframework.org/schema/osgi";

    @Override
    public void init() {
        registerBeanDefinitionParser("reference", new ReferenceParser());
        registerBeanDefinitionParser("service", new ServiceParser());
    }

    private static String required(Element element, String attribute, ParserContext context) {
        String value = element.getAttribute(attribute).trim();
        if (value.isEmpty()) {
            context.getReaderContext().error("<osgi:" + element.getLocalName() + "> needs the attribute "
                    + attribute, element);
        }
        return value;
    }

    private static final class ReferenceParser implements BeanDefinitionParser {
        @Override
        public BeanDefinition parse(Element element, ParserContext context) {
            BeanDefinitionBuilder builder = BeanDefinitionBuilder.genericBeanDefinition(OsgiReferenceFactoryBean.class)
                    .addPropertyReference("bundleContext", "bundleContext")
                    .addPropertyValue("interfaceName", required(element, "interface", context))
                    .addPropertyValue("beanName", element.getAttribute("bean-name"))
                    .addPropertyValue("filter", element.getAttribute("filter"));
            if (!element.getAttribute("timeout").isBlank()) {
                builder.addPropertyValue("timeout", Long.parseLong(element.getAttribute("timeout").trim()));
            }
            context.getRegistry().registerBeanDefinition(required(element, "id", context),
                    builder.getBeanDefinition());
            return null;
        }
    }

    private static final class ServiceParser implements BeanDefinitionParser {
        @Override
        public BeanDefinition parse(Element element, ParserContext context) {
            BeanDefinitionBuilder builder = BeanDefinitionBuilder.genericBeanDefinition(OsgiServiceExporter.class)
                    .addPropertyReference("bundleContext", "bundleContext")
                    .addPropertyValue("targetBeanName", required(element, "ref", context))
                    .addPropertyValue("interfaceName", required(element, "interface", context));
            String id = element.getAttribute("id").isBlank()
                    ? element.getAttribute("ref") + "OsgiService" : element.getAttribute("id");
            context.getRegistry().registerBeanDefinition(id, builder.getBeanDefinition());
            return null;
        }
    }
}
