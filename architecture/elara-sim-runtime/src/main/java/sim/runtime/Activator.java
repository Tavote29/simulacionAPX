package sim.runtime;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

import jakarta.servlet.Servlet;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bbva.elara.configuration.manager.application.factory.ApplicationConfigurationServiceFactory;
import com.bbva.elara.utility.jdbc.connector.factory.JdbcUtilsFactory;

import sim.runtime.channel.AdviceTable;
import sim.runtime.channel.PgRestServiceServlet;
import sim.runtime.channel.TransactionExecutor;
import sim.runtime.channel.TransactionRegistry;
import sim.runtime.config.ApplicationConfigurationServiceFactoryImpl;
import sim.runtime.db.Database;
import sim.runtime.jdbc.JdbcUtilsFactoryImpl;
import sim.runtime.spring.ExtenderState;
import sim.runtime.spring.OsgiReferenceFactoryBean;
import sim.runtime.spring.SpringXmlExtender;

/**
 * Starts the simulated architecture: database, architecture services for the libraries (jdbcUtilsFactory,
 * applicationConfigurationServiceFactory), Spring XML extender, transaction registry and HTTP endpoints.
 */
public class Activator implements BundleActivator {

    private static final Logger LOGGER = LoggerFactory.getLogger(Activator.class);

    /** Whiteboard property names (OSGi Servlet Whiteboard spec). */
    static final String SERVLET_PATTERN = "osgi.http.whiteboard.servlet.pattern";
    static final String SERVLET_NAME = "osgi.http.whiteboard.servlet.name";

    private final List<ServiceRegistration<?>> registrations = new ArrayList<>();
    private Database database;
    private SpringXmlExtender extender;
    private TransactionRegistry registry;

    @Override
    public void start(BundleContext context) throws Exception {
        Path config = RuntimeHome.config();
        Path data = RuntimeHome.data();
        Files.createDirectories(data);
        database = Database.open(data, config.resolve("db"));

        register(context, JdbcUtilsFactory.class, new JdbcUtilsFactoryImpl(database.dataSource()),
                beanName("jdbcUtilsFactory"));
        register(context, ApplicationConfigurationServiceFactory.class,
                new ApplicationConfigurationServiceFactoryImpl(config), beanName("applicationConfigurationServiceFactory"));

        ExtenderState extenderState = new ExtenderState();
        extender = new SpringXmlExtender(context, extenderState);
        extender.open();
        registry = new TransactionRegistry(context);
        registry.open();

        TransactionExecutor executor = new TransactionExecutor(registry::find, new AdviceTable(config),
                database.transactionManager(), config);
        register(context, Servlet.class, new PgRestServiceServlet(executor, System.getProperty("simu.cors.origin")),
                servlet(PgRestServiceServlet.PATH, "apx-pgrestservice"));
        register(context, Servlet.class, new StatusServlet(context, extenderState, registry),
                servlet(StatusServlet.PATH, "sim-status"));
        register(context, Servlet.class, new org.h2.server.web.JakartaWebServlet(),
                servlet("/h2console/*", "h2console"));

        LOGGER.info("Simulated architecture runtime started ({}); database {}; config {}", StatusReport.RUNTIME_LABEL,
                database.url(), config);
    }

    @Override
    public void stop(BundleContext context) {
        for (int i = registrations.size() - 1; i >= 0; i--) {
            try {
                registrations.get(i).unregister();
            } catch (IllegalStateException alreadyGone) {
                // The framework already removed it.
            }
        }
        registrations.clear();
        if (registry != null) {
            registry.close();
        }
        if (extender != null) {
            extender.close();
        }
        if (database != null) {
            database.close();
        }
        LOGGER.info("Simulated architecture runtime stopped");
    }

    private <T> void register(BundleContext context, Class<T> type, T service, Hashtable<String, Object> props) {
        registrations.add(context.registerService(type, service, props));
    }

    private static Hashtable<String, Object> beanName(String name) {
        Hashtable<String, Object> props = new Hashtable<>();
        props.put(OsgiReferenceFactoryBean.BEAN_NAME_PROPERTY, name);
        return props;
    }

    private static Hashtable<String, Object> servlet(String pattern, String name) {
        Hashtable<String, Object> props = new Hashtable<>();
        props.put(SERVLET_PATTERN, pattern);
        props.put(SERVLET_NAME, name);
        return props;
    }
}
