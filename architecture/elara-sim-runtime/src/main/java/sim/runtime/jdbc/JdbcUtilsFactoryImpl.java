package sim.runtime.jdbc;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;

import javax.sql.DataSource;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;

import com.bbva.elara.utility.jdbc.JdbcUtils;
import com.bbva.elara.utility.jdbc.connector.factory.JdbcUtilsFactory;

/**
 * Published by the runtime as the {@code jdbcUtilsFactory} architecture service. Each library gets its own
 * {@link JdbcUtils} with the queries of its {@code sql-[BSN].properties}.
 */
public final class JdbcUtilsFactoryImpl implements JdbcUtilsFactory {

    private final DataSource dataSource;

    public JdbcUtilsFactoryImpl(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public JdbcUtils getJdbcUtils(BundleContext bundleContext) {
        Bundle bundle = bundleContext.getBundle();
        String fileName = SqlCatalog.fileNameFor(bundle.getSymbolicName());
        URL entry = bundle.getEntry(fileName);
        try (InputStream in = entry == null ? null : entry.openStream()) {
            return new JdbcUtilsImpl(SqlCatalog.load(fileName, in), dataSource);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + fileName + " of " + bundle.getSymbolicName() + ": "
                    + e.getMessage(), e);
        }
    }
}
