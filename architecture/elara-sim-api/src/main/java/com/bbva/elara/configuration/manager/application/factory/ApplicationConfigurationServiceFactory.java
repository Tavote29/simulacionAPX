/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.configuration.manager.application.factory;

import org.osgi.framework.BundleContext;

import com.bbva.elara.configuration.manager.application.ApplicationConfigurationService;

/**
 * Architecture service imported by every library in {@code UUAARnnn-arc-osgi.xml} (General, pag. 40).
 * (Simulator: the factory method name is inferred from the JDBC one, General pag. 35.)
 */
public interface ApplicationConfigurationServiceFactory {

    ApplicationConfigurationService getApplicationConfigurationService(BundleContext bundleContext);
}
