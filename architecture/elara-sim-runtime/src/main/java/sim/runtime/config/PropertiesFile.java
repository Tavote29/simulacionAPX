package sim.runtime.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Properties;

/** UTF-8 properties file reloaded when it changes on disk (so editing config/ needs no restart). */
public final class PropertiesFile {

    private final Path path;
    private Properties properties = new Properties();
    private FileTime loadedAt;

    public PropertiesFile(Path path) {
        this.path = path;
    }

    public synchronized Properties get() {
        try {
            if (!Files.exists(path)) {
                properties = new Properties();
                loadedAt = null;
                return properties;
            }
            FileTime modified = Files.getLastModifiedTime(path);
            if (!modified.equals(loadedAt)) {
                Properties fresh = new Properties();
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    fresh.load(reader);
                }
                properties = fresh;
                loadedAt = modified;
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + path + ": " + e.getMessage(), e);
        }
        return properties;
    }

    public Path path() {
        return path;
    }
}
