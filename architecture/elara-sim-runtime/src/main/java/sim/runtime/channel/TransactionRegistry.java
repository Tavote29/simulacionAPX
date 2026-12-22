package sim.runtime.channel;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;
import org.osgi.util.tracker.ServiceTracker;
import org.osgi.util.tracker.ServiceTrackerCustomizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bbva.elara.transaction.AbstractTransaction;

import sim.descriptor.DescriptorException;
import sim.descriptor.DescriptorReader;
import sim.descriptor.TransactionDescriptor;
import sim.spi.TransactionProvider;

/**
 * Keeps the deployed transactions. A transaction bundle announces itself through its activator
 * ({@link TransactionProvider}); the registry reads its descriptor and checks the naming rules.
 */
public final class TransactionRegistry implements ServiceTrackerCustomizer<TransactionProvider, RegisteredTransaction> {

    private static final Logger LOGGER = LoggerFactory.getLogger(TransactionRegistry.class);

    private final BundleContext runtimeContext;
    private final ServiceTracker<TransactionProvider, RegisteredTransaction> tracker;
    private final Map<String, RegisteredTransaction> byKey = new ConcurrentHashMap<>();
    private final Map<String, RegisteredTransaction> byBundle = new ConcurrentHashMap<>();

    public TransactionRegistry(BundleContext runtimeContext) {
        this.runtimeContext = runtimeContext;
        this.tracker = new ServiceTracker<>(runtimeContext, TransactionProvider.class, this);
    }

    public void open() {
        tracker.open();
    }

    public void close() {
        tracker.close();
    }

    /** Usable transaction for {@code SIMUT001-01-MX}, or null. */
    public RegisteredTransaction find(String key) {
        return byKey.get(key);
    }

    /** All transaction bundles, usable or not, by bundle name. */
    public Map<String, RegisteredTransaction> snapshot() {
        return new TreeMap<>(byBundle);
    }

    @Override
    public RegisteredTransaction addingService(ServiceReference<TransactionProvider> reference) {
        Bundle bundle = reference.getBundle();
        TransactionProvider provider = runtimeContext.getService(reference);
        RegisteredTransaction entry = register(bundle, provider.getTransactionClass());
        byBundle.put(bundle.getSymbolicName(), entry);
        if (entry.usable()) {
            RegisteredTransaction previous = byKey.put(entry.descriptor().key(), entry);
            if (previous != null && previous.bundle().getBundleId() != bundle.getBundleId()) {
                LOGGER.warn("Transaction {} is now served by {} instead of {}", entry.descriptor().key(),
                        bundle.getSymbolicName(), previous.bundle().getSymbolicName());
            }
            LOGGER.info("Transaction {} registered ({})", entry.descriptor().key(), entry.type().getName());
        } else {
            LOGGER.error("Transaction bundle {} NOT registered: {}", bundle.getSymbolicName(), entry.error());
        }
        return entry;
    }

    @Override
    public void modifiedService(ServiceReference<TransactionProvider> reference, RegisteredTransaction entry) {
        // Nothing changes while the bundle is active.
    }

    @Override
    public void removedService(ServiceReference<TransactionProvider> reference, RegisteredTransaction entry) {
        byBundle.remove(entry.bundle().getSymbolicName(), entry);
        if (entry.usable()) {
            byKey.remove(entry.descriptor().key(), entry);
            LOGGER.info("Transaction {} unregistered", entry.descriptor().key());
        }
        runtimeContext.ungetService(reference);
    }

    static RegisteredTransaction register(Bundle bundle, Class<? extends AbstractTransaction> type) {
        List<URL> descriptors = descriptorFiles(bundle);
        if (descriptors.size() != 1) {
            return failure(bundle, type, "the bundle must contain exactly one descriptor [UUAA]T[CODE]-[VERSION]-"
                    + "[COUNTRY].xml; it contains " + descriptors.size());
        }
        URL url = descriptors.get(0);
        String fileName = url.getPath().substring(url.getPath().lastIndexOf('/') + 1);
        TransactionDescriptor descriptor;
        try (InputStream in = url.openStream()) {
            descriptor = DescriptorReader.read(in, fileName);
        } catch (DescriptorException | IOException e) {
            return failure(bundle, type, e.getMessage());
        }
        String expectedClass = descriptor.javaPackage() + "." + descriptor.transactionClassName();
        if (!expectedClass.equals(type.getName())) {
            return failure(bundle, type, "the transaction class must be " + expectedClass + " (General, pags. 83 and "
                    + "88); it is " + type.getName());
        }
        return new RegisteredTransaction(descriptor, type, bundle, Json.newMapper(), null);
    }

    private static RegisteredTransaction failure(Bundle bundle, Class<? extends AbstractTransaction> type,
                                                 String error) {
        return new RegisteredTransaction(null, type, bundle, null, error);
    }

    private static List<URL> descriptorFiles(Bundle bundle) {
        Enumeration<URL> entries = bundle.findEntries("/", "*.xml", false);
        if (entries == null) {
            return List.of();
        }
        List<URL> result = new ArrayList<>();
        for (URL url : Collections.list(entries)) {
            String name = url.getPath().substring(url.getPath().lastIndexOf('/') + 1);
            if (DescriptorReader.FILE_NAME.matcher(name).matches()) {
                result.add(url);
            }
        }
        return result;
    }
}
