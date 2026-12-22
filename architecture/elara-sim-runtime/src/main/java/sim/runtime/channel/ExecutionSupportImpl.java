package sim.runtime.channel;

import java.util.ArrayList;
import java.util.List;

import org.osgi.framework.BundleContext;
import org.osgi.util.tracker.ServiceTracker;

import com.bbva.elara.configuration.manager.application.ApplicationConfigurationService;

import sim.runtime.spring.ServiceUnavailableException;
import sim.spi.ExecutionSupport;

/** Runtime services for one execution: libraries (from the transaction's bundle) and configuration. */
final class ExecutionSupportImpl implements ExecutionSupport {

    static final long LIBRARY_TIMEOUT_MS = 10_000L;

    private final BundleContext transactionContext;
    private final ApplicationConfigurationService configuration;
    private final List<ServiceTracker<?, ?>> trackers = new ArrayList<>();

    ExecutionSupportImpl(BundleContext transactionContext, ApplicationConfigurationService configuration) {
        this.transactionContext = transactionContext;
        this.configuration = configuration;
    }

    @Override
    public <T> T getServiceLibrary(Class<T> serviceInterface) {
        ServiceTracker<T, T> tracker = new ServiceTracker<>(transactionContext, serviceInterface, null);
        tracker.open();
        trackers.add(tracker);
        try {
            T service = tracker.waitForService(LIBRARY_TIMEOUT_MS);
            if (service == null) {
                throw new ServiceUnavailableException("No library publishes " + serviceInterface.getName()
                        + " (waited " + LIBRARY_TIMEOUT_MS + " ms): is it deployed and is its Spring context "
                        + "started? (sim status)");
            }
            return service;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("Interrupted while waiting for " + serviceInterface.getName());
        }
    }

    @Override
    public String getProperty(String key) {
        return configuration.getProperty(key);
    }

    /** Releases the services used during the execution. */
    void release() {
        trackers.forEach(ServiceTracker::close);
        trackers.clear();
    }
}
