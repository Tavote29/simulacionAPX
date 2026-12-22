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
 * Unit tests of SIMUT00501MXTransaction with the pattern of Arquitectura, pags. 166-169: the transaction is an anonymous subclass
 * whose parameters and libraries come from maps controlled by the test.
 */
public class SIMUT00501MXTransactionTest {

    private static final String ACCOUNT_ID = "0100000001";

    private Map<String, Object> parameters;
    private Map<Class<?>, Object> serviceLibraries;

    @Mock
    private ApplicationConfigurationService applicationConfigurationService;

    @Mock
    private CommonRequestHeader commonRequestHeader;

    @Mock
    private SIMUR001 simuR001;

    private AutoCloseable mocks;

    private final SIMUT00501MXTransaction transaction = new SIMUT00501MXTransaction() {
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
        this.transaction.setContext(new Context());
        parameters = new HashMap<>();
        serviceLibraries = new HashMap<>();
        serviceLibraries.put(SIMUR001.class, simuR001);
    }

    @After
    public void tearDown() throws Exception {
        mocks.close();
    }

    /** Simulates a library that leaves an advice in the execution context. */
    private void libraryAdds(String code) {
        transaction.getContext().addAdvice(new Advice(code));
    }

    @Test
    public void executeDeletesTheAccount() {
        parameters.put("accountId", ACCOUNT_ID);

        transaction.execute();

        verify(simuR001).executeDeleteAccount(ACCOUNT_ID);
        assertEquals(Severity.OK, transaction.getSeverity());
    }

    @Test
    public void executeAnswersResourceNotFound() {
        parameters.put("accountId", "0199999999");
        org.mockito.Mockito.doAnswer(invocation -> {
            libraryAdds("SIMU00000001");
            return null;
        }).when(simuR001).executeDeleteAccount("0199999999");

        transaction.execute();

        assertEquals(Severity.RESOURCE_NOT_FOUND_ENR, transaction.getSeverity());
    }

    @Test
    public void executeRejectsAnAccountWithBalance() {
        parameters.put("accountId", ACCOUNT_ID);
        org.mockito.Mockito.doAnswer(invocation -> {
            libraryAdds("SIMU00000004");
            return null;
        }).when(simuR001).executeDeleteAccount(ACCOUNT_ID);

        transaction.execute();

        assertEquals(Severity.ENR, transaction.getSeverity());
    }
}
