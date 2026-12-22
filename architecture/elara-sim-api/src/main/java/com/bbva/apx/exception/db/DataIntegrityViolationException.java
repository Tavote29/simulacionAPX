/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.apx.exception.db;

/**
 * An access violated a database integrity constraint (foreign key, not null...).
 * One of the exceptions an application may catch (Patrones y antipatrones, pag. 14).
 */
public class DataIntegrityViolationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DataIntegrityViolationException(String message) {
        super(message);
    }

    public DataIntegrityViolationException(String message, Throwable cause) {
        super(message, cause);
    }
}
