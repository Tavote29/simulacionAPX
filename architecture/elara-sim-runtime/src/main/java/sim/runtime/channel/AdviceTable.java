package sim.runtime.channel;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import com.bbva.elara.domain.transaction.Advice;

import sim.runtime.config.PropertiesFile;

/**
 * Error table: descriptions of the advice codes. In APX it is managed in the operations console and every UUAA has
 * its own code range (APX Online, pag. 44); in the simulator it is {@code config/advices-[UUAA].properties}, plus the
 * architecture's own {@code ARQ*} codes.
 */
public final class AdviceTable {

    private final Path configDir;
    private final Properties architecture = new Properties();
    private final Map<Path, PropertiesFile> files = new ConcurrentHashMap<>();

    public AdviceTable(Path configDir) {
        this.configDir = configDir;
        try (InputStream in = AdviceTable.class.getResourceAsStream("/sim/runtime/arch-advices.properties")) {
            architecture.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException | NullPointerException e) {
            throw new IllegalStateException("Cannot load the architecture advices", e);
        }
    }

    /** Description of the advice: its own one, or the table's pattern filled with its arguments. */
    public String describe(Advice advice) {
        if (advice.getDescription() != null) {
            return advice.getDescription();
        }
        String pattern = pattern(advice.getCode());
        if (pattern == null) {
            return "Aviso " + advice.getCode() + " sin descripcion en la tabla de errores (config/advices-"
                    + uuaaOf(advice.getCode()) + ".properties)";
        }
        return new MessageFormat(pattern, Locale.ROOT).format(advice.getArguments());
    }

    String pattern(String code) {
        if (code == null) {
            return null;
        }
        String value = architecture.getProperty(code);
        if (value != null) {
            return value;
        }
        if (configDir != null && Files.isDirectory(configDir)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(configDir, "advices-*.properties")) {
                for (Path path : stream) {
                    value = files.computeIfAbsent(path, PropertiesFile::new).get().getProperty(code);
                    if (value != null) {
                        return value;
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read the error table in " + configDir, e);
            }
        }
        return null;
    }

    private static String uuaaOf(String code) {
        return code.length() >= 4 ? code.substring(0, 4) : code;
    }
}
