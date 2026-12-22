/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.utility.jdbc.connector.factory;

import org.osgi.framework.BundleContext;

import com.bbva.elara.utility.jdbc.JdbcUtils;

/** Architecture service that libraries import in {@code UUAARnnn-arc-osgi.xml} (General, pags. 35 and 40). */
public interface JdbcUtilsFactory {

    JdbcUtils getJdbcUtils(BundleContext bundleContext);
}
