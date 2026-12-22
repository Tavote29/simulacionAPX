package com.bbva.simu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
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
import com.bbva.simu.dto.accounts.AccountDTO;
import com.bbva.simu.lib.r001.SIMUR001;

/**
 * Unit tests of SIMUT00301MXTransaction with the pattern of Arquitectura, pags. 166-169: the transaction is an anonymous subclass
 * whose parameters and libraries come from maps controlled by the test.
 */
public class SIMUT00301MXTransactionTest {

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

    private final SIMUT00301MXTransaction transaction = new SIMUT00301MXTransaction() {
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
    public void executeOpensTheAccount() {
        AccountDTO input = new AccountDTO();
        input.setAccountId(ACCOUNT_ID);
        AccountDTO created = new AccountDTO();
        created.setAccountId(ACCOUNT_ID);
        parameters.put("account", input);
        when(simuR001.executeCreateAccount(input)).thenReturn(created);

        transaction.execute();

        assertSame(created, parameters.get("account"));
        assertEquals(Severity.OK, transaction.getSeverity());
    }

    @Test
    public void executeRejectsADuplicatedAccountWithoutRollback() {
        AccountDTO input = new AccountDTO();
        input.setAccountId(ACCOUNT_ID);
        parameters.put("account", input);
        when(simuR001.executeCreateAccount(input)).thenAnswer(invocation -> {
            libraryAdds("SIMU00000002");
            return null;
        });

        transaction.execute();

        assertSame(input, parameters.get("account"));
        assertEquals(Severity.ENR, transaction.getSeverity());
    }
}
