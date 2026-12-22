/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.transaction;

import java.util.List;

import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;

import com.bbva.elara.domain.transaction.Advice;
import com.bbva.elara.domain.transaction.Context;
import com.bbva.elara.domain.transaction.Severity;
import com.bbva.elara.domain.transaction.request.header.CommonRequestHeader;

import sim.spi.ExecutionSupport;
import sim.spi.TransactionProvider;

/**
 * Base class of every transaction (General, pags. 88-90; Arquitectura, pags. 163-168).
 *
 * <p>The generated {@code AbstractUUAATnnnVVCCTransaction} extends it and turns the parameters of the descriptor
 * into getters and setters; the transaction class implements only {@link #execute()}.</p>
 *
 * <p>The transaction class is also the {@code Bundle-Activator} of its bundle (General, pag. 83): when the bundle
 * starts, it announces itself to the runtime.</p>
 */
public abstract class AbstractTransaction implements BundleActivator {

    private Context context;
    private ServiceRegistration<TransactionProvider> registration;

    /** Business logic of the transaction: call libraries and fill the output parameters. */
    public abstract void execute();

    // ------------------------------------------------------------------ OSGi activator

    @Override
    public void start(BundleContext bundleContext) {
        registration = bundleContext.registerService(TransactionProvider.class,
                new TransactionProvider(getClass()), null);
    }

    @Override
    public void stop(BundleContext bundleContext) {
        if (registration != null) {
            registration.unregister();
            registration = null;
        }
    }

    // ------------------------------------------------------------------ context

    public void setContext(Context context) {
        this.context = context;
    }

    public Context getContext() {
        return context;
    }

    private Context requireContext() {
        if (context == null) {
            throw new IllegalStateException("The transaction has no context: call setContext(new Context())");
        }
        return context;
    }

    // ------------------------------------------------------------------ parameters

    /** Value of an input parameter defined in the descriptor. */
    protected Object getParameter(String field) {
        return requireContext().getParameters().get(field);
    }

    /** Sets an output parameter defined in the descriptor. */
    protected void addParameter(String field, Object obj) {
        requireContext().getOutputParameters().put(field, obj);
    }

    protected CommonRequestHeader getRequestHeader() {
        return requireContext().getRequestHeader();
    }

    // ------------------------------------------------------------------ libraries and configuration

    /** Library published as an OSGi service, e.g. {@code getServiceLibrary(SIMUR001.class)} (General, pag. 44). */
    protected <T> T getServiceLibrary(Class<T> serviceInterface) {
        return requireSupport().getServiceLibrary(serviceInterface);
    }

    /** Application configuration property. */
    public String getProperty(String keyProperty) {
        return requireSupport().getProperty(keyProperty);
    }

    private ExecutionSupport requireSupport() {
        ExecutionSupport support = requireContext().getExecutionSupport();
        if (support == null) {
            throw new IllegalStateException("No runtime available. In unit tests override getServiceLibrary and "
                    + "getProperty (Arquitectura, pag. 168).");
        }
        return support;
    }

    // ------------------------------------------------------------------ advices and severity

    /** Adds an advice whose description is in the error table. */
    public void addAdvice(String codAdvice) {
        requireContext().addAdvice(new Advice(codAdvice));
    }

    /** Adds an advice whose description in the error table has dynamic arguments. */
    public void addAdvice(String codAdvice, Object... args) {
        requireContext().addAdvice(new Advice(codAdvice, null, args));
    }

    /** Adds an advice with its own description instead of the error table one (special messages only). */
    public void addAdviceWithDescription(String codAdvice, String description) {
        requireContext().addAdvice(new Advice(codAdvice, description));
    }

    /** Last advice added by the transaction or by the libraries it called, or {@code null}. */
    public Advice getAdvice() {
        return requireContext().getAdvice();
    }

    public List<Advice> getAdviceList() {
        return requireContext().getAdviceList();
    }

    /**
     * Sets the final severity of the execution. Only the transaction decides it (APX Online, pags. 42-43).
     *
     * @throws IllegalArgumentException with {@link Severity#ERROR}, which is reserved for the architecture
     *                                  (APX Online, pag. 44)
     */
    public void setSeverity(Severity severity) {
        if (severity == Severity.ERROR) {
            throw new IllegalArgumentException("Severity.ERROR is reserved for the architecture; applications "
                    + "cannot use it (APX Online, pag. 44)");
        }
        requireContext().setSeverity(severity);
    }

    public Severity getSeverity() {
        return requireContext().getSeverity();
    }
}
