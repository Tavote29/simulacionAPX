package com.bbva.simu;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.bbva.elara.configuration.manager.application.ApplicationConfigurationService;
import com.bbva.elara.domain.transaction.Advice;
import com.bbva.elara.domain.transaction.Context;
import com.bbva.elara.domain.transaction.Severity;
import com.bbva.elara.domain.transaction.request.header.CommonRequestHeader;
import com.bbva.simu.lib.r001.SIMUR001;

/**
 * Unit tests of the transaction with the pattern of Arquitectura, pags. 166-169: the transaction is an anonymous
 * subclass whose parameters and libraries come from maps controlled by the test.
 */
public class SIMUT00601MXTransactionTest {

    private Map<String, Object> parameters;
    private Map<Class<?>, Object> serviceLibraries;

    @Mock
    private ApplicationConfigurationService applicationConfigurationService;

    @Mock
    private CommonRequestHeader commonRequestHeader;

    @Mock
    private SIMUR001 simuR001;

    private AutoCloseable mocks;

    private final SIMUT00601MXTransaction transaction = new SIMUT00601MXTransaction() {
        @Override
        protected void addParameter(String field, Object obj) {
            if (parameters != null) {
                parameters.put(field, obj);
            }
        }

        @Override
        protected Object getParameter(String field) {
            return parameters.get(field);
        }

        @Override
        @SuppressWarnings("unchecked")
        protected <T> T getServiceLibrary(Class<T> serviceInterface) {
            return (T) serviceLibraries.get(serviceInterface);
        }

        @Override
        public String getProperty(String keyProperty) {
            return applicationConfigurationService.getProperty(keyProperty);
        }

        @Override
        protected CommonRequestHeader getRequestHeader() {
            return commonRequestHeader;
        }
    };

    @Before
    public void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        initializeTransaction();
        setServiceLibrary(SIMUR001.class, simuR001);
    }

    @After
    public void tearDown() throws Exception {
        mocks.close();
    }

    private void initializeTransaction() {
        this.transaction.setContext(new Context());
        parameters = new HashMap<>();
        serviceLibraries = new HashMap<>();
    }

    private void setServiceLibrary(Class<?> clasz, Object mockObject) {
        serviceLibraries.put(clasz, mockObject);
    }

    @Test
    public void executeReturnsTheActiveAccountCount() {
        parameters.put("statusType", "ACTIVE");
        when(simuR001.executeGetAccountCountByStatus("ACTIVE")).thenReturn(3L);

        transaction.execute();

        assertEquals(Long.valueOf(3L), parameters.get("accountsNumber"));
        assertEquals(Severity.OK, transaction.getSeverity());
        verify(simuR001).executeGetAccountCountByStatus("ACTIVE");
    }

    @Test
    public void executeReportsAnAdviceWhenTheStatusIsInvalid() {
        parameters.put("statusType", "INVALID");
        when(simuR001.executeGetAccountCountByStatus("INVALID")).thenAnswer(invocation -> {
            transaction.getContext().addAdvice(new Advice("SIMU00000003", null, "the status is invalid"));
            return null;
        });

        transaction.execute();

        assertEquals("SIMU00000003", transaction.getAdvice().getCode());
        assertEquals(Severity.ENR, transaction.getSeverity());
        verify(simuR001).executeGetAccountCountByStatus("INVALID");
    }
}
