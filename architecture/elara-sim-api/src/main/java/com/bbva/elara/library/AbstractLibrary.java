/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.library;

import java.util.List;

import com.bbva.elara.domain.transaction.Advice;
import com.bbva.elara.domain.transaction.Context;
import com.bbva.elara.domain.transaction.ThreadContext;

/**
 * Base class of the generated {@code UUAARnnnAbstract} of every library (Arquitectura, pag. 68).
 *
 * <p>A library reports errors with {@code addAdvice}; it does not throw exceptions to its consumer
 * (Patrones y antipatrones, pag. 6). The severity is decided by the transaction.</p>
 */
public abstract class AbstractLibrary {

    public void addAdvice(String codAdvice) {
        requireContext().addAdvice(new Advice(codAdvice));
    }

    public void addAdvice(String codAdvice, Object... args) {
        requireContext().addAdvice(new Advice(codAdvice, null, args));
    }

    public void addAdviceWithDescription(String codAdvice, String description) {
        requireContext().addAdvice(new Advice(codAdvice, description));
    }

    public Advice getAdvice() {
        return requireContext().getAdvice();
    }

    public List<Advice> getAdviceList() {
        return requireContext().getAdviceList();
    }

    private static Context requireContext() {
        Context context = ThreadContext.get();
        if (context == null) {
            throw new IllegalStateException("No execution context. In unit tests call ThreadContext.set(new Context())"
                    + " (Arquitectura, pag. 193)");
        }
        return context;
    }
}
