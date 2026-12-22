/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.utility.jdbc;

import java.util.List;
import java.util.Map;

/**
 * JDBC utility of a library (General, pags. 35 and 44; Arquitectura, pags. 180-181).
 *
 * <p>Every query is referenced by its key in {@code sql-UUAARnnnIMPL.properties}, whose values have the form
 * {@code logicalResource;SQL}. Use BIND variables: {@code :name} with a {@code Map} or {@code ?} with positional
 * arguments (Patrones y antipatrones, pag. 12).</p>
 *
 * <p>Errors arrive as the catchable APX exceptions of {@code com.bbva.apx.exception.db}.</p>
 */
public interface JdbcUtils {

    int queryForInt(String queryId, Map<String, Object> parameters);

    int queryForInt(String queryId, Object... parameters);

    long queryForLong(String queryId, Map<String, Object> parameters);

    long queryForLong(String queryId, Object... parameters);

    String queryForString(String queryId, Map<String, Object> parameters);

    String queryForString(String queryId, Object... parameters);

    /** Exactly one row; otherwise {@code NoResultException} or {@code IncorrectResultSizeException}. */
    Map<String, Object> queryForMap(String queryId, Map<String, Object> parameters);

    Map<String, Object> queryForMap(String queryId, Object... parameters);

    List<Map<String, Object>> queryForList(String queryId, Map<String, Object> parameters);

    List<Map<String, Object>> queryForList(String queryId, Object... parameters);

    /** INSERT, UPDATE or DELETE; returns the number of affected rows. */
    int update(String queryId, Map<String, Object> parameters);

    int update(String queryId, Object... parameters);
}
