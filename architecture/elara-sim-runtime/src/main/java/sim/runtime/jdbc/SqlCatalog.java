package sim.runtime.jdbc;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Named queries of a library: {@code sql-[UUAA]R[nnn]IMPL.properties}, with lines {@code key=logicalResource;SQL}
 * (General, pag. 44).
 */
public final class SqlCatalog {

    /** One named query. */
    public record NamedQuery(String key, String logicalResource, String sql) {
    }

    private final String fileName;
    private final Map<String, NamedQuery> queries;

    private SqlCatalog(String fileName, Map<String, NamedQuery> queries) {
        this.fileName = fileName;
        this.queries = Collections.unmodifiableMap(queries);
    }

    public static String fileNameFor(String librarySymbolicName) {
        return "sql-" + librarySymbolicName + ".properties";
    }

    public static SqlCatalog load(String fileName, InputStream in) throws IOException {
        Map<String, NamedQuery> queries = new LinkedHashMap<>();
        if (in != null) {
            Properties properties = new Properties();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String key : properties.stringPropertyNames()) {
                String value = properties.getProperty(key).trim();
                int separator = value.indexOf(';');
                if (separator <= 0) {
                    throw new IOException(fileName + ": the query " + key + " must have the form "
                            + "logicalResource;SQL (General, pag. 44)");
                }
                queries.put(key, new NamedQuery(key, value.substring(0, separator).trim(),
                        value.substring(separator + 1).trim()));
            }
        }
        return new SqlCatalog(fileName, queries);
    }

    public NamedQuery get(String key) {
        NamedQuery query = queries.get(key);
        if (query == null) {
            throw new IllegalArgumentException("The query '" + key + "' does not exist in " + fileName);
        }
        return query;
    }

    public Map<String, NamedQuery> all() {
        return queries;
    }
}
