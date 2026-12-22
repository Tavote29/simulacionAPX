package com.bbva.simu.lib.r001.impl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.bbva.apx.exception.db.DuplicateKeyException;
import com.bbva.apx.exception.db.NoResultException;
import com.bbva.elara.configuration.manager.application.ApplicationConfigurationService;
import com.bbva.elara.domain.transaction.Context;
import com.bbva.elara.domain.transaction.ThreadContext;
import com.bbva.elara.utility.jdbc.JdbcUtils;
import com.bbva.simu.dto.accounts.AccountDTO;

/**
 * Unit tests of the accounts library, as in Arquitectura, pags. 191-193: architecture services are mocked and the
 * execution context is set with ThreadContext.
 */
public class SIMUR001ImplTest {

    private static final String ACCOUNT_ID = "0100000001";

    @Mock
    private ApplicationConfigurationService applicationConfigurationService;

    @Mock
    private JdbcUtils jdbcUtils;

    @InjectMocks
    private SIMUR001Impl simuR001;

    @Captor
    private ArgumentCaptor<Map<String, Object>> parametersCaptor;

    private AutoCloseable mocks;

    @Before
    public void setUp() {
        mocks = MockitoAnnotations.openMocks(this);
        ThreadContext.set(new Context());
    }

    @After
    public void tearDown() throws Exception {
        ThreadContext.remove();
        mocks.close();
    }


    // ------------------------------------------------------------------ executeGetAccount

    @Test
    public void executeGetAccountReturnsTheAccount() {
        when(jdbcUtils.queryForMap(eq(SIMUR001Impl.QUERY_SELECT_BY_ID), anyMap())).thenReturn(row(ACCOUNT_ID, "15230.50"));

        AccountDTO account = simuR001.executeGetAccount(ACCOUNT_ID);

        assertEquals(ACCOUNT_ID, account.getAccountId());
        assertEquals("Ana Torres Ruiz", account.getHolderName());
        assertEquals(new BigDecimal("15230.50"), account.getBalanceAmount());
        assertEquals(LocalDate.of(2024, 2, 15), account.getOpeningDate());
        assertNull(simuR001.getAdvice());
    }

    @Test
    public void executeGetAccountAddsAnAdviceWhenTheAccountDoesNotExist() {
        accountDoesNotExist();

        assertNull(simuR001.executeGetAccount("0199999999"));
        assertAdvice(SIMUR001Impl.ACCOUNT_NOT_FOUND, "0199999999");
    }

    @Test
    public void toAccountAcceptsLocalDateColumns() {
        Map<String, Object> row = row(ACCOUNT_ID, "1.00");
        row.put("OPENING_DATE", LocalDate.of(2020, 1, 1));
        assertEquals(LocalDate.of(2020, 1, 1), SIMUR001Impl.toAccount(row).getOpeningDate());
    }

    // ------------------------------------------------------------------ executeListAccounts

    @Test
    public void executeListAccountsMapsEveryRow() {
        when(jdbcUtils.queryForList(eq(SIMUR001Impl.QUERY_SELECT_ALL), anyMap()))
                .thenReturn(List.of(row("0100000001", "1.00"), row("0100000002", "0.00")));

        List<AccountDTO> accounts = simuR001.executeListAccounts();

        assertEquals(2, accounts.size());
        assertEquals("0100000002", accounts.get(1).getAccountId());
    }

    // ------------------------------------------------------------------ executeCreateAccount

    @Test
    public void executeCreateAccountAppliesDefaultsAndInserts() {
        when(applicationConfigurationService.getDefaultProperty(SIMUR001Impl.DEFAULT_CURRENCY_PROPERTY, "MXN"))
                .thenReturn("USD");
        AccountDTO account = new AccountDTO();
        account.setAccountId("0100000009");
        account.setHolderName("Rosa Lima");

        AccountDTO created = simuR001.executeCreateAccount(account);

        assertEquals("USD", created.getCurrencyCode());
        assertEquals(SIMUR001Impl.STATUS_ACTIVE, created.getStatusType());
        assertEquals(new BigDecimal("0.00"), created.getBalanceAmount());
        assertEquals(LocalDate.now(), created.getOpeningDate());
        verify(jdbcUtils).update(eq(SIMUR001Impl.QUERY_INSERT), parametersCaptor.capture());
        assertEquals("Rosa Lima", parametersCaptor.getValue().get("holderName"));
        assertNull(simuR001.getAdvice());
    }

    @Test
    public void executeCreateAccountRejectsADuplicatedIdentifier() {
        when(jdbcUtils.update(eq(SIMUR001Impl.QUERY_INSERT), anyMap())).thenThrow(new DuplicateKeyException("dup"));

        assertNull(simuR001.executeCreateAccount(newAccount("0100000001")));
        assertAdvice(SIMUR001Impl.ACCOUNT_ALREADY_EXISTS, "0100000001");
    }

    @Test
    public void executeCreateAccountRejectsInvalidFields() {
        assertInvalidOnCreate(newAccount("12AB"), "accountId");

        AccountDTO noHolder = newAccount("0100000009");
        noHolder.setHolderName(" ");
        assertInvalidOnCreate(noHolder, "holderName");

        AccountDTO badCurrency = newAccount("0100000009");
        badCurrency.setCurrencyCode("pesos");
        assertInvalidOnCreate(badCurrency, "currencyCode");

        AccountDTO badStatus = newAccount("0100000009");
        badStatus.setStatusType("OPEN");
        assertInvalidOnCreate(badStatus, "statusType");

        AccountDTO negative = newAccount("0100000009");
        negative.setBalanceAmount(new BigDecimal("-1.00"));
        assertInvalidOnCreate(negative, "balanceAmount");

        verify(jdbcUtils, never()).update(eq(SIMUR001Impl.QUERY_INSERT), anyMap());
    }

    // ------------------------------------------------------------------ executeUpdateAccount

    @Test
    public void executeUpdateAccountChangesOnlyTheGivenFields() {
        when(jdbcUtils.queryForMap(eq(SIMUR001Impl.QUERY_SELECT_BY_ID), anyMap())).thenReturn(row(ACCOUNT_ID, "5.00"));
        AccountDTO changes = new AccountDTO();
        changes.setAccountId(ACCOUNT_ID);
        changes.setStatusType("BLOCKED");

        AccountDTO updated = simuR001.executeUpdateAccount(changes);

        assertEquals("BLOCKED", updated.getStatusType());
        assertEquals("Ana Torres Ruiz", updated.getHolderName());
        verify(jdbcUtils).update(eq(SIMUR001Impl.QUERY_UPDATE), parametersCaptor.capture());
        assertEquals("BLOCKED", parametersCaptor.getValue().get("statusType"));
    }

    @Test
    public void executeUpdateAccountChangesTheHolder() {
        when(jdbcUtils.queryForMap(eq(SIMUR001Impl.QUERY_SELECT_BY_ID), anyMap())).thenReturn(row(ACCOUNT_ID, "5.00"));
        AccountDTO changes = new AccountDTO();
        changes.setAccountId(ACCOUNT_ID);
        changes.setHolderName("Ana Torres de Lima");

        assertEquals("Ana Torres de Lima", simuR001.executeUpdateAccount(changes).getHolderName());
    }

    @Test
    public void executeUpdateAccountNeedsSomethingToChange() {
        AccountDTO changes = new AccountDTO();
        changes.setAccountId(ACCOUNT_ID);

        assertNull(simuR001.executeUpdateAccount(changes));
        assertAdvice(SIMUR001Impl.INVALID_FIELD, "holderName/statusType");
    }

    @Test
    public void executeUpdateAccountRejectsInvalidValues() {
        AccountDTO badId = new AccountDTO();
        badId.setAccountId("x");
        badId.setStatusType("BLOCKED");
        assertNull(simuR001.executeUpdateAccount(badId));
        assertAdvice(SIMUR001Impl.INVALID_FIELD, "accountId");

        AccountDTO badStatus = new AccountDTO();
        badStatus.setAccountId(ACCOUNT_ID);
        badStatus.setStatusType("OPEN");
        assertNull(simuR001.executeUpdateAccount(badStatus));
        assertAdvice(SIMUR001Impl.INVALID_FIELD, "statusType");

        AccountDTO badHolder = new AccountDTO();
        badHolder.setAccountId(ACCOUNT_ID);
        badHolder.setHolderName("");
        assertNull(simuR001.executeUpdateAccount(badHolder));
        assertAdvice(SIMUR001Impl.INVALID_FIELD, "holderName");
    }

    @Test
    public void executeUpdateAccountReportsAMissingAccount() {
        accountDoesNotExist();
        AccountDTO changes = new AccountDTO();
        changes.setAccountId("0199999999");
        changes.setStatusType("CLOSED");

        assertNull(simuR001.executeUpdateAccount(changes));
        assertAdvice(SIMUR001Impl.ACCOUNT_NOT_FOUND, "0199999999");
        verify(jdbcUtils, never()).update(eq(SIMUR001Impl.QUERY_UPDATE), anyMap());
    }

    // ------------------------------------------------------------------ executeDeleteAccount

    @Test
    public void executeDeleteAccountDeletesAnAccountWithoutBalance() {
        when(jdbcUtils.queryForMap(eq(SIMUR001Impl.QUERY_SELECT_BY_ID), anyMap())).thenReturn(row(ACCOUNT_ID, "0.00"));

        simuR001.executeDeleteAccount(ACCOUNT_ID);

        verify(jdbcUtils).update(eq(SIMUR001Impl.QUERY_DELETE), anyMap());
        assertNull(simuR001.getAdvice());
    }

    @Test
    public void executeDeleteAccountKeepsAnAccountWithBalance() {
        when(jdbcUtils.queryForMap(eq(SIMUR001Impl.QUERY_SELECT_BY_ID), anyMap())).thenReturn(row(ACCOUNT_ID, "10.50"));

        simuR001.executeDeleteAccount(ACCOUNT_ID);

        assertAdvice(SIMUR001Impl.ACCOUNT_WITH_BALANCE, ACCOUNT_ID);
        assertEquals("10.50", simuR001.getAdvice().getArguments()[1]);
        verify(jdbcUtils, never()).update(eq(SIMUR001Impl.QUERY_DELETE), any(Map.class));
    }

    @Test
    public void executeDeleteAccountReportsAMissingAccount() {
        accountDoesNotExist();

        simuR001.executeDeleteAccount("0199999999");

        assertAdvice(SIMUR001Impl.ACCOUNT_NOT_FOUND, "0199999999");
        verify(jdbcUtils, never()).update(eq(SIMUR001Impl.QUERY_DELETE), any(Map.class));
    }

    // ------------------------------------------------------------------ executeGetAccountCountByStatus

    @Test
    public void executeGetAccountCountByStatusReturnsTheActiveAccountCount() {
        when(jdbcUtils.queryForLong(eq(SIMUR001Impl.QUERY_COUNT_BY_STATUS_TYPE), anyMap())).thenReturn(3L);

        assertEquals(Long.valueOf(3L), simuR001.executeGetAccountCountByStatus(SIMUR001Impl.STATUS_ACTIVE));
        verify(jdbcUtils).queryForLong(eq(SIMUR001Impl.QUERY_COUNT_BY_STATUS_TYPE), parametersCaptor.capture());
        assertEquals(SIMUR001Impl.STATUS_ACTIVE, parametersCaptor.getValue().get("statusType"));
        assertNull(simuR001.getAdvice());
    }

    @Test
    public void executeGetAccountCountByStatusRejectsAnInvalidStatus() {
        assertNull(simuR001.executeGetAccountCountByStatus("INVALID"));

        assertAdvice(SIMUR001Impl.INVALID_FIELD, "the status is invalid");
        verify(jdbcUtils, never()).queryForLong(eq(SIMUR001Impl.QUERY_COUNT_BY_STATUS_TYPE), anyMap());
    }

    // ------------------------------------------------------------------ helpers

    private void accountDoesNotExist() {
        when(jdbcUtils.queryForMap(eq(SIMUR001Impl.QUERY_SELECT_BY_ID), anyMap()))
                .thenThrow(new NoResultException("no rows"));
    }

    private void assertInvalidOnCreate(AccountDTO account, String field) {
        assertNull(simuR001.executeCreateAccount(account));
        assertAdvice(SIMUR001Impl.INVALID_FIELD, field);
    }

    private void assertAdvice(String code, String firstArgument) {
        assertEquals(code, simuR001.getAdvice().getCode());
        assertEquals(firstArgument, simuR001.getAdvice().getArguments()[0]);
    }

    private static AccountDTO newAccount(String accountId) {
        AccountDTO account = new AccountDTO();
        account.setAccountId(accountId);
        account.setHolderName("Rosa Lima");
        account.setCurrencyCode("MXN");
        return account;
    }

    private static Map<String, Object> row(String accountId, String balance) {
        Map<String, Object> row = new HashMap<>();
        row.put("ACCOUNT_ID", accountId);
        row.put("HOLDER_NAME", "Ana Torres Ruiz");
        row.put("CURRENCY_CODE", "MXN");
        row.put("BALANCE_AMOUNT", new BigDecimal(balance));
        row.put("STATUS_TYPE", "ACTIVE");
        row.put("OPENING_DATE", java.sql.Date.valueOf("2024-02-15"));
        return row;
    }
}
