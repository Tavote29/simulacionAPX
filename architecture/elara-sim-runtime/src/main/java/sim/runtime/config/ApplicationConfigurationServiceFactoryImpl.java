package sim.runtime.config;

import java.nio.file.Path;

import org.osgi.framework.BundleContext;

import com.bbva.elara.configuration.manager.application.ApplicationConfigurationService;
import com.bbva.elara.configuration.manager.application.factory.ApplicationConfigurationServiceFactory;

/** Published by the runtime as the {@code applicationConfigurationServiceFactory} architecture service. */
public final class ApplicationConfigurationServiceFactoryImpl implements ApplicationConfigurationServiceFactory {

    private final Path configDir;

    public ApplicationConfigurationServiceFactoryImpl(Path configDir) {
        this.configDir = configDir;
    }

    @Override
    public ApplicationConfigurationService getApplicationConfigurationService(BundleContext bundleContext) {
        return ApplicationConfigurationServiceImpl.forUuaa(configDir,
                ApplicationConfigurationServiceImpl.uuaaOf(bundleContext.getBundle().getSymbolicName()));
    }
}
