package sim.runtime.db;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import org.h2.jdbcx.JdbcConnectionPool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * H2 database of the simulator (the APX local environment also uses H2, General pag. 78).
 *
 * <p>On the first start it runs {@code config/db/schema.sql} and {@code config/db/data.sql}. To start over, stop
 * the runtime and delete {@code runtime/data}.</p>
 */
public final class Database implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(Database.class);

    private final JdbcConnectionPool pool;
    private final DataSourceTransactionManager transactionManager;
    private final String url;

    private Database(String url) {
        this.url = url;
        this.pool = JdbcConnectionPool.create(url, "sa", "");
        this.pool.setMaxConnections(10);
        this.transactionManager = new DataSourceTransactionManager(pool);
    }

    /** File database under {@code dataDir}, initialised from {@code scriptsDir} if it has no tables yet. */
    public static Database open(Path dataDir, Path scriptsDir) throws SQLException {
        Path file = dataDir.resolve("simu").toAbsolutePath();
        Database database = new Database("jdbc:h2:file:" + file.toString().replace('\\', '/'));
        database.initialise(scriptsDir);
        return database;
    }

    /** In-memory database, for tests. */
    public static Database inMemory(String name, Path scriptsDir) throws SQLException {
        Database database = new Database("jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1");
        database.initialise(scriptsDir);
        return database;
    }

    private void initialise(Path scriptsDir) throws SQLException {
        try (Connection connection = pool.getConnection(); Statement statement = connection.createStatement()) {
            if (userTables(statement) > 0) {
                return;
            }
            for (String script : new String[] {"schema.sql", "data.sql"}) {
                Path path = scriptsDir == null ? null : scriptsDir.resolve(script);
                if (path != null && Files.exists(path)) {
                    statement.execute("RUNSCRIPT FROM '" + path.toAbsolutePath().toString().replace('\\', '/')
                            .replace("'", "''") + "' CHARSET 'UTF-8'");
                    LOGGER.info("Database initialised with {}", path);
                }
            }
        }
    }

    private static int userTables(Statement statement) throws SQLException {
        try (ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA NOT IN ('INFORMATION_SCHEMA')")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public DataSource dataSource() {
        return pool;
    }

    public PlatformTransactionManager transactionManager() {
        return transactionManager;
    }

    public String url() {
        return url;
    }

    @Override
    public void close() {
        try (Connection connection = pool.getConnection(); Statement statement = connection.createStatement()) {
            if (url.startsWith("jdbc:h2:file:")) {
                statement.execute("SHUTDOWN");
            }
        } catch (SQLException e) {
            LOGGER.warn("Could not shut the database down cleanly: {}", e.getMessage());
        } finally {
            pool.dispose();
        }
    }
}
