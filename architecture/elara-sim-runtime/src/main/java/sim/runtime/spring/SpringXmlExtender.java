package sim.runtime.spring;

import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.BundleEvent;
import org.osgi.framework.wiring.BundleWiring;
import org.osgi.util.tracker.BundleTracker;
import org.osgi.util.tracker.BundleTrackerCustomizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.xml.DefaultNamespaceHandlerResolver;
import org.springframework.beans.factory.xml.NamespaceHandler;
import org.springframework.beans.factory.xml.NamespaceHandlerResolver;
import org.springframework.beans.factory.xml.XmlBeanDefinitionReader;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.UrlResource;

/**
 * Simplified replacement of Spring DM: when a bundle with {@code META-INF/spring/*.xml} becomes ACTIVE, it builds a
 * Spring context from those files; when the bundle stops, it closes the context (and its services disappear).
 */
public final class SpringXmlExtender implements BundleTrackerCustomizer<Object> {

    private static final Logger LOGGER = LoggerFactory.getLogger(SpringXmlExtender.class);
    private static final String SPRING_FOLDER = "META-INF/spring";
    private static final Object FAILED = new Object();

    private final BundleTracker<Object> tracker;
    private final ExtenderState state;
    private final NamespaceHandlerResolver namespaceResolver;

    public SpringXmlExtender(BundleContext runtimeContext, ExtenderState state) {
        this.state = state;
        ClassLoader runtimeLoader = SpringXmlExtender.class.getClassLoader();
        DefaultNamespaceHandlerResolver defaults = new DefaultNamespaceHandlerResolver(runtimeLoader);
        OsgiNamespaceHandler osgiHandler = new OsgiNamespaceHandler();
        osgiHandler.init();
        this.namespaceResolver = uri -> {
            if (OsgiNamespaceHandler.NAMESPACE.equals(uri)) {
                return osgiHandler;
            }
            NamespaceHandler handler = defaults.resolve(uri);
            return handler;
        };
        this.tracker = new BundleTracker<>(runtimeContext, Bundle.ACTIVE, this);
    }

    public void open() {
        tracker.open();
    }

    public void close() {
        tracker.close();
    }

    @Override
    public Object addingBundle(Bundle bundle, BundleEvent event) {
        List<URL> files = springFiles(bundle);
        if (files.isEmpty()) {
            return null;
        }
        String name = bundle.getSymbolicName();
        try {
            GenericApplicationContext context = createContext(bundle, files);
            List<String> services = new ArrayList<>();
            context.getBeansOfType(OsgiServiceExporter.class).values()
                    .forEach(exporter -> services.add(exporter.getInterfaceName()));
            state.started(name, services);
            LOGGER.info("Spring context of {} started ({} XML files, services {})", name, files.size(), services);
            return context;
        } catch (RuntimeException | LinkageError e) {
            String reason = rootMessage(e);
            state.failed(name, reason);
            LOGGER.error("Spring context of {} FAILED: {}", name, reason, e);
            return FAILED;
        }
    }

    @Override
    public void modifiedBundle(Bundle bundle, BundleEvent event, Object context) {
        // Nothing to do: the context lives while the bundle is ACTIVE.
    }

    @Override
    public void removedBundle(Bundle bundle, BundleEvent event, Object context) {
        if (context instanceof GenericApplicationContext springContext) {
            springContext.close();
            LOGGER.info("Spring context of {} closed", bundle.getSymbolicName());
        }
        state.removed(bundle.getSymbolicName());
    }

    private GenericApplicationContext createContext(Bundle bundle, List<URL> files) {
        ClassLoader bundleLoader = bundle.adapt(BundleWiring.class).getClassLoader();
        GenericApplicationContext context = new GenericApplicationContext();
        context.setClassLoader(bundleLoader);
        context.setDisplayName(bundle.getSymbolicName());
        context.getBeanFactory().registerSingleton("bundleContext", bundle.getBundleContext());

        XmlBeanDefinitionReader reader = new XmlBeanDefinitionReader(context);
        reader.setValidationMode(XmlBeanDefinitionReader.VALIDATION_NONE);
        reader.setNamespaceAware(true);
        reader.setNamespaceHandlerResolver(namespaceResolver);
        reader.setBeanClassLoader(bundleLoader);

        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(bundleLoader);
        try {
            for (URL file : files) {
                reader.loadBeanDefinitions(new UrlResource(file));
            }
            context.refresh();
        } catch (RuntimeException | LinkageError e) {
            context.close();
            throw e;
        } finally {
            thread.setContextClassLoader(previous);
        }
        return context;
    }

    static List<URL> springFiles(Bundle bundle) {
        Enumeration<URL> entries = bundle.findEntries(SPRING_FOLDER, "*.xml", false);
        if (entries == null) {
            return List.of();
        }
        List<URL> files = Collections.list(entries);
        files.sort(Comparator.comparing(URL::getPath));
        return files;
    }

    static String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage() == null ? root.getClass().getName()
                : root.getClass().getSimpleName() + ": " + root.getMessage();
        return message.length() > 500 ? message.substring(0, 500) + "..." : message;
    }
}
