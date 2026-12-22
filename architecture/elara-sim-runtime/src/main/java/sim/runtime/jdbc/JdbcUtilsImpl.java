package sim.runtime.jdbc;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import com.bbva.apx.exception.db.DataIntegrityViolationException;
import com.bbva.apx.exception.db.DuplicateKeyException;
import com.bbva.apx.exception.db.IncorrectResultSizeException;
import com.bbva.apx.exception.db.NoResultException;
import com.bbva.apx.exception.db.TimeoutException;
import com.bbva.elara.utility.jdbc.JdbcUtils;

/**
 * {@link JdbcUtils} of one library over the simulator's H2 database. It joins the database transaction the channel
 * opens around each execution, so the severity decides commit or rollback.
 */
public final class JdbcUtilsImpl implements JdbcUtils {

    private static final Logger LOGGER = LoggerFactory.getLogger(JdbcUtilsImpl.class);

    private final SqlCatalog catalog;
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public JdbcUtilsImpl(SqlCatalog catalog, DataSource dataSource) {
        this.catalog = catalog;
        this.jdbc = new JdbcTemplate(dataSource);
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    @Override
    public int queryForInt(String queryId, Map<String, Object> parameters) {
        return toInt(queryId, run(queryId, () -> named.queryForObject(sql(queryId), parameters, Number.class)));
    }

    @Override
    public int queryForInt(String queryId, Object... parameters) {
        return toInt(queryId, run(queryId, () -> jdbc.queryForObject(sql(queryId), Number.class, parameters)));
    }

    @Override
    public long queryForLong(String queryId, Map<String, Object> parameters) {
        return toLong(queryId, run(queryId, () -> named.queryForObject(sql(queryId), parameters, Number.class)));
    }

    @Override
    public long queryForLong(String queryId, Object... parameters) {
        return toLong(queryId, run(queryId, () -> jdbc.queryForObject(sql(queryId), Number.class, parameters)));
    }

    @Override
    public String queryForString(String queryId, Map<String, Object> parameters) {
        return run(queryId, () -> named.queryForObject(sql(queryId), parameters, String.class));
    }

    @Override
    public String queryForString(String queryId, Object... parameters) {
        return run(queryId, () -> jdbc.queryForObject(sql(queryId), String.class, parameters));
    }

    @Override
    public Map<String, Object> queryForMap(String queryId, Map<String, Object> parameters) {
        return run(queryId, () -> named.queryForMap(sql(queryId), parameters));
    }

    @Override
    public Map<String, Object> queryForMap(String queryId, Object... parameters) {
        return run(queryId, () -> jdbc.queryForMap(sql(queryId), parameters));
    }

    @Override
    public List<Map<String, Object>> queryForList(String queryId, Map<String, Object> parameters) {
        return run(queryId, () -> named.queryForList(sql(queryId), parameters));
    }

    @Override
    public List<Map<String, Object>> queryForList(String queryId, Object... parameters) {
        return run(queryId, () -> jdbc.queryForList(sql(queryId), parameters));
    }

    @Override
    public int update(String queryId, Map<String, Object> parameters) {
        return run(queryId, () -> named.update(sql(queryId), parameters));
    }

    @Override
    public int update(String queryId, Object... parameters) {
        return run(queryId, () -> jdbc.update(sql(queryId), parameters));
    }

    private String sql(String queryId) {
        return catalog.get(queryId).sql();
    }

    private static int toInt(String queryId, Number value) {
        if (value == null) {
            throw new NoResultException("The query " + queryId + " returned null");
        }
        return value.intValue();
    }

    private static long toLong(String queryId, Number value) {
        if (value == null) {
            throw new NoResultException("The query " + queryId + " returned null");
        }
        return value.longValue();
    }

    /** Runs a query and turns Spring's exceptions into the catchable APX ones. */
    private <T> T run(String queryId, Supplier<T> query) {
        LOGGER.debug("JdbcUtils query {}", queryId);
        try {
            return query.get();
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new DuplicateKeyException("Duplicate key executing " + queryId, e);
        } catch (EmptyResultDataAccessException e) {
            throw new NoResultException("No result executing " + queryId, e);
        } catch (IncorrectResultSizeDataAccessException e) {
            throw new IncorrectResultSizeException("Incorrect result size executing " + queryId + ": expected "
                    + e.getExpectedSize() + ", actual " + e.getActualSize(), e);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new DataIntegrityViolationException("Data integrity violation executing " + queryId, e);
        } catch (QueryTimeoutException e) {
            throw new TimeoutException("Timeout executing " + queryId, e);
        } catch (DataAccessException e) {
            throw new IllegalStateException("Database error executing " + queryId + ": "
                    + e.getMostSpecificCause().getMessage(), e);
        }
    }
}
