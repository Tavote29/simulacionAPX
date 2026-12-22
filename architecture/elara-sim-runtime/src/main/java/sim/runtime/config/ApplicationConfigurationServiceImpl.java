package sim.runtime.config;

import java.nio.file.Path;

import com.bbva.elara.configuration.manager.application.ApplicationConfigurationService;

/** Configuration of one UUAA, read from {@code config/[UUAA].properties}. */
public final class ApplicationConfigurationServiceImpl implements ApplicationConfigurationService {

    private final PropertiesFile file;

    public ApplicationConfigurationServiceImpl(Path file) {
        this.file = new PropertiesFile(file);
    }

    public static ApplicationConfigurationServiceImpl forUuaa(Path configDir, String uuaa) {
        return new ApplicationConfigurationServiceImpl(configDir.resolve(uuaa + ".properties"));
    }

    /** First four characters of a component name (SIMUR001IMPL, SIMUT001-01-MX...). */
    public static String uuaaOf(String componentName) {
        return componentName == null || componentName.length() < 4 ? "" : componentName.substring(0, 4);
    }

    @Override
    public String getProperty(String key) {
        return file.get().getProperty(key);
    }

    @Override
    public String getDefaultProperty(String key, String defaultValue) {
        return file.get().getProperty(key, defaultValue);
    }
}
