package com.bbva.elara.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;

import com.bbva.elara.domain.transaction.Context;
import com.bbva.elara.domain.transaction.RequestHeaderParamsName;
import com.bbva.elara.domain.transaction.Severity;

import sim.spi.ExecutionSupport;
import sim.spi.TransactionProvider;

class AbstractTransactionTest {

    static class SampleTransaction extends AbstractTransaction {
        @Override
        public void execute() {
            addParameter("greeting", "hello " + getParameter("name"));
        }
    }

    private final SampleTransaction transaction = new SampleTransaction();
    private Context context;

    @BeforeEach
    void setUp() {
        context = new Context();
        transaction.setContext(context);
    }

    @Test
    void readsInputAndWritesOutputParameters() {
        context.getParameters().put("name", "Ana");
        transaction.execute();
        assertEquals("hello Ana", context.getOutputParameters().get("greeting"));
    }

    @Test
    void advicesAreKeptInOrderAndGetAdviceReturnsTheLastOne() {
        assertNull(transaction.getAdvice());
        transaction.addAdvice("SIMU00000001");
        transaction.addAdvice("SIMU00000002", "A-1");
        transaction.addAdviceWithDescription("SIMU00000003", "custom");
        assertEquals(3, transaction.getAdviceList().size());
        assertEquals("SIMU00000003", transaction.getAdvice().getCode());
        assertEquals("custom", transaction.getAdvice().getDescription());
        assertEquals("A-1", transaction.getAdviceList().get(1).getArguments()[0]);
    }

    @Test
    void severityErrorIsReservedForTheArchitecture() {
        transaction.setSeverity(Severity.ENR);
        assertSame(Severity.ENR, transaction.getSeverity());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> transaction.setSeverity(Severity.ERROR));
        assertTrue(e.getMessage().contains("APX Online"));
    }

    @Test
    void librariesAndPropertiesComeFromTheRuntime() {
        assertThrows(IllegalStateException.class, () -> transaction.getServiceLibrary(Runnable.class));
        ExecutionSupport support = mock(ExecutionSupport.class);
        Runnable library = () -> { };
        when(support.getServiceLibrary(Runnable.class)).thenReturn(library);
        when(support.getProperty("key")).thenReturn("value");
        context.setExecutionSupport(support);
        assertSame(library, transaction.getServiceLibrary(Runnable.class));
        assertEquals("value", transaction.getProperty("key"));
    }

    @Test
    void requestHeaderIsReadable() {
        context.getRequestHeader().setHeaderParameter(RequestHeaderParamsName.USERCODE, "U001");
        assertEquals("U001", transaction.getRequestHeader().getHeaderParameter(RequestHeaderParamsName.USERCODE));
    }

    @Test
    void withoutContextFailsWithAClearMessage() {
        SampleTransaction noContext = new SampleTransaction();
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> noContext.getParameter("x"));
        assertTrue(e.getMessage().contains("setContext"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void activatorRegistersAndUnregistersTheTransaction() {
        BundleContext bundleContext = mock(BundleContext.class);
        ServiceRegistration<TransactionProvider> registration = mock(ServiceRegistration.class);
        when(bundleContext.registerService(eq(TransactionProvider.class), any(TransactionProvider.class), isNull()))
                .thenReturn(registration);
        transaction.start(bundleContext);
        transaction.stop(bundleContext);
        verify(registration).unregister();
    }

    @Test
    void severityCodesAndHttpStatusFollowTheDocumentation() {
        assertEquals("00", Severity.OK.getReturnCode());
        assertEquals(200, Severity.WARN.getHttpStatus());
        assertEquals(409, Severity.ENR.getHttpStatus());
        assertTrue(Severity.EWR.isRollback());
        assertEquals("64", Severity.RESOURCE_NOT_FOUND_ENR.getReturnCode());
        assertEquals(404, Severity.RESOURCE_NOT_FOUND_EWR.getHttpStatus());
        assertEquals(500, Severity.ERROR.getHttpStatus());
    }
}
