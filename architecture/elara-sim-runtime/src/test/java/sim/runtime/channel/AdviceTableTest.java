package sim.runtime.channel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.bbva.elara.domain.transaction.Advice;

class AdviceTableTest {

    @TempDir
    Path config;

    @Test
    void describesArchitectureApplicationAndUnknownCodes() throws Exception {
        Files.writeString(config.resolve("advices-SIMU.properties"), "SIMU00000001=La cuenta {0} no existe\n",
                StandardCharsets.UTF_8);
        AdviceTable table = new AdviceTable(config);

        assertEquals("Falta la cabecera obligatoria country-code",
                table.describe(new Advice("ARQ00000001", null, "country-code")));
        assertEquals("La cuenta 0100000009 no existe", table.describe(new Advice("SIMU00000001", null, "0100000009")));
        assertEquals("propia", table.describe(new Advice("SIMU00000001", "propia")));
        assertTrue(table.describe(new Advice("SIMU00000077")).contains("config/advices-SIMU.properties"));
    }

    @Test
    void reloadsTheFileWhenItChanges() throws Exception {
        Path file = config.resolve("advices-SIMU.properties");
        Files.writeString(file, "SIMU00000002=uno\n", StandardCharsets.UTF_8);
        AdviceTable table = new AdviceTable(config);
        assertEquals("uno", table.describe(new Advice("SIMU00000002")));
        Files.writeString(file, "SIMU00000002=dos\n", StandardCharsets.UTF_8);
        Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() + 5000));
        assertEquals("dos", table.describe(new Advice("SIMU00000002")));
    }
}
