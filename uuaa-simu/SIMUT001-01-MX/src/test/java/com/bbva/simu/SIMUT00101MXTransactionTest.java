package com.bbva.simu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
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
import com.bbva.simu.dto.accounts.AccountDTO;
import com.bbva.simu.lib.r001.SIMUR001;

/**
 * Unit tests of the transaction with the pattern of Arquitectura, pags. 166-169: the transaction is an anonymous
 * subclass whose parameters and libraries come from maps controlled by the test.
 */
public class SIMUT00101MXTransactionTest {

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

    private final SIMUT00101MXTransaction transaction = new SIMUT00101MXTransaction() {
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
    public void executeReturnsTheAccount() {
        AccountDTO account = new AccountDTO();
        account.setAccountId(ACCOUNT_ID);
        parameters.put("accountId", ACCOUNT_ID);
        when(simuR001.executeGetAccount(ACCOUNT_ID)).thenReturn(account);

        transaction.execute();

        assertSame(account, parameters.get("account"));
        assertEquals(Severity.OK, transaction.getSeverity());
        verify(simuR001).executeGetAccount(ACCOUNT_ID);
    }

    @Test
    public void executeAnswersResourceNotFoundWhenTheAccountDoesNotExist() {
        parameters.put("accountId", "0199999999");
        when(simuR001.executeGetAccount("0199999999")).thenAnswer(invocation -> {
            transaction.getContext().addAdvice(new Advice("SIMU00000001", null, "0199999999"));
            return null;
        });

        transaction.execute();

        assertNull(parameters.get("account"));
        assertEquals(Severity.RESOURCE_NOT_FOUND_ENR, transaction.getSeverity());
    }

    @Test
    public void executeRejectsOtherAdvicesWithoutRollback() {
        parameters.put("accountId", ACCOUNT_ID);
        when(simuR001.executeGetAccount(ACCOUNT_ID)).thenAnswer(invocation -> {
            transaction.getContext().addAdvice(new Advice("SIMU00000099"));
            return null;
        });

        transaction.execute();

        assertEquals(Severity.ENR, transaction.getSeverity());
    }
}
