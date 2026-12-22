/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.configuration.manager.application;

/** Application configuration of a UUAA (Arquitectura, pag. 182). */
public interface ApplicationConfigurationService {

    /** Property value, or {@code null} if it is not defined. */
    String getProperty(String key);

    /** Property value, or {@code defaultValue} if it is not defined. */
    String getDefaultProperty(String key, String defaultValue);
}
