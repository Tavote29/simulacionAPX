/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.apx.exception.db;

/**
 * A query expected to return one row returned none.
 * One of the exceptions an application may catch (Patrones y antipatrones, pag. 14).
 */
public class NoResultException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public NoResultException(String message) {
        super(message);
    }

    public NoResultException(String message, Throwable cause) {
        super(message, cause);
    }
}
