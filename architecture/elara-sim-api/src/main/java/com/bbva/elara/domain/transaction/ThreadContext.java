/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.domain.transaction;

/**
 * Context bound to the current thread. Libraries reach it through {@code AbstractLibrary}; library unit tests
 * set it with {@code ThreadContext.set(new Context())} (Arquitectura, pag. 193).
 */
public final class ThreadContext {

    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();

    private ThreadContext() {
    }

    public static Context get() {
        return CURRENT.get();
    }

    public static void set(Context context) {
        if (context == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(context);
        }
    }

    public static void remove() {
        CURRENT.remove();
    }
}
