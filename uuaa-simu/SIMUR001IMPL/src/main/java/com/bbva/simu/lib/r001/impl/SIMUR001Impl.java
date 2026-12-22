package com.bbva.simu.lib.r001.impl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bbva.apx.exception.db.DuplicateKeyException;
import com.bbva.apx.exception.db.NoResultException;
import com.bbva.simu.dto.accounts.AccountDTO;

/**
 * Business logic and data access of the accounts library.
 */
public class SIMUR001Impl extends SIMUR001Abstract {

    private static final Logger LOGGER = LoggerFactory.getLogger(SIMUR001Impl.class);

    /** Advice: the account does not exist. */
    static final String ACCOUNT_NOT_FOUND = "SIMU00000001";
    /** Advice: an account with that identifier already exists. */
    static final String ACCOUNT_ALREADY_EXISTS = "SIMU00000002";
    /** Advice: a field has an invalid value. */
    static final String INVALID_FIELD = "SIMU00000003";
    /** Advice: the account cannot be deleted because it still has a balance. */
    static final String ACCOUNT_WITH_BALANCE = "SIMU00000004";

    static final String QUERY_SELECT_BY_ID = "account.select.by.id";
    static final String QUERY_SELECT_ALL = "account.select.all";
    static final String QUERY_INSERT = "account.insert";
    static final String QUERY_UPDATE = "account.update";
    static final String QUERY_DELETE = "account.delete";
    static final String QUERY_COUNT_BY_STATUS_TYPE = "account.count.by.status";


    static final String DEFAULT_CURRENCY_PROPERTY = "account.default.currency";
    static final String STATUS_ACTIVE = "ACTIVE";
    static final Set<String> STATUSES = Set.of(STATUS_ACTIVE, "BLOCKED", "CLOSED");

    private static final int HOLDER_NAME_MAX_LENGTH = 80;
    private static final BigDecimal ZERO_BALANCE = new BigDecimal("0.00");

    @Override
    public AccountDTO executeGetAccount(String accountId) {
        try {
            Map<String, Object> row = this.jdbcUtils.queryForMap(QUERY_SELECT_BY_ID, idParameter(accountId));
            LOGGER.debug("Account {} found", accountId);
            return toAccount(row);
        } catch (NoResultException e) {
            LOGGER.warn("Account {} not found", accountId);
            this.addAdvice(ACCOUNT_NOT_FOUND, accountId);
            return null;
        }
    }

    @Override
    public List<AccountDTO> executeListAccounts() {
        List<AccountDTO> accounts = new ArrayList<>();
        for (Map<String, Object> row : this.jdbcUtils.queryForList(QUERY_SELECT_ALL, new HashMap<>())) {
            accounts.add(toAccount(row));
        }
        LOGGER.debug("{} accounts listed", accounts.size());
        return accounts;
    }

    @Override
    public AccountDTO executeCreateAccount(AccountDTO account) {
        AccountDTO toCreate = withDefaults(account);
        if (!isValidId(toCreate.getAccountId()) || !isValidHolder(toCreate.getHolderName())
                || !isValidCurrency(toCreate.getCurrencyCode()) || !isValidStatus(toCreate.getStatusType())
                || !isValidBalance(toCreate.getBalanceAmount())) {
            return null;
        }
        try {
            this.jdbcUtils.update(QUERY_INSERT, toParameters(toCreate));
        } catch (DuplicateKeyException e) {
            LOGGER.warn("Account {} already exists", toCreate.getAccountId());
            this.addAdvice(ACCOUNT_ALREADY_EXISTS, toCreate.getAccountId());
            return null;
        }
        LOGGER.info("Account {} created", toCreate.getAccountId());
        return toCreate;
    }

    @Override
    public AccountDTO executeUpdateAccount(AccountDTO changes) {
        if (!isValidId(changes.getAccountId())) {
            return null;
        }
        if (changes.getHolderName() == null && changes.getStatusType() == null) {
            this.addAdvice(INVALID_FIELD, "holderName/statusType", "at least one is required");
            return null;
        }
        if (changes.getHolderName() != null && !isValidHolder(changes.getHolderName())
                || changes.getStatusType() != null && !isValidStatus(changes.getStatusType())) {
            return null;
        }
        AccountDTO current = executeGetAccount(changes.getAccountId());
        if (current == null) {
            return null;
        }
        if (changes.getHolderName() != null) {
            current.setHolderName(changes.getHolderName());
        }
        if (changes.getStatusType() != null) {
            current.setStatusType(changes.getStatusType());
        }
        this.jdbcUtils.update(QUERY_UPDATE, toParameters(current));
        LOGGER.info("Account {} updated", current.getAccountId());
        return current;
    }

    @Override
    public void executeDeleteAccount(String accountId) {
        AccountDTO current = executeGetAccount(accountId);
        if (current == null) {
            return;
        }
        if (current.getBalanceAmount().signum() != 0) {
            LOGGER.warn("Account {} has balance {}", accountId, current.getBalanceAmount());
            this.addAdvice(ACCOUNT_WITH_BALANCE, accountId, current.getBalanceAmount().toPlainString());
            return;
        }
        this.jdbcUtils.update(QUERY_DELETE, idParameter(accountId));
        LOGGER.info("Account {} deleted", accountId);
    }

    @Override
    public Long executeGetAccountCountByStatus(String statusType) {
        if (!isValidStatus(statusType)) {
            this.addAdvice(INVALID_FIELD, "the status is invalid");
            return null;
        }
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("statusType", statusType);
        long accounts = this.jdbcUtils.queryForLong(QUERY_COUNT_BY_STATUS_TYPE, parameters);
        LOGGER.info("Count:" + accounts);
        return accounts;
    }

    // ------------------------------------------------------------------ validation

    private AccountDTO withDefaults(AccountDTO account) {
        AccountDTO result = new AccountDTO();
        result.setAccountId(account.getAccountId());
        result.setHolderName(account.getHolderName());
        result.setCurrencyCode(account.getCurrencyCode() != null ? account.getCurrencyCode()
                : this.applicationConfigurationService.getDefaultProperty(DEFAULT_CURRENCY_PROPERTY, "MXN"));
        result.setStatusType(account.getStatusType() != null ? account.getStatusType() : STATUS_ACTIVE);
        result.setBalanceAmount(account.getBalanceAmount() != null ? account.getBalanceAmount() : ZERO_BALANCE);
        result.setOpeningDate(account.getOpeningDate() != null ? account.getOpeningDate() : LocalDate.now());
        return result;
    }

    private boolean isValidId(String accountId) {
        return check(accountId != null && accountId.matches("\\d{10}"), "accountId", accountId);
    }

    private boolean isValidHolder(String holderName) {
        return check(holderName != null && !holderName.isBlank() && holderName.length() <= HOLDER_NAME_MAX_LENGTH,
                "holderName", holderName);
    }

    private boolean isValidCurrency(String currencyCode) {
        return check(currencyCode != null && currencyCode.matches("[A-Z]{3}"), "currencyCode", currencyCode);
    }

    private boolean isValidStatus(String statusType) {
        return check(STATUSES.contains(statusType), "statusType", statusType);
    }

    private boolean isValidBalance(BigDecimal balanceAmount) {
        return check(balanceAmount.signum() >= 0 && balanceAmount.scale() <= 2, "balanceAmount", balanceAmount);
    }

    private boolean check(boolean valid, String field, Object value) {
        if (!valid) {
            this.addAdvice(INVALID_FIELD, field, String.valueOf(value));
        }
        return valid;
    }

    // ------------------------------------------------------------------ mapping

    private static Map<String, Object> idParameter(String accountId) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("accountId", accountId);
        return parameters;
    }

    private static Map<String, Object> toParameters(AccountDTO account) {
        Map<String, Object> parameters = idParameter(account.getAccountId());
        parameters.put("holderName", account.getHolderName());
        parameters.put("currencyCode", account.getCurrencyCode());
        parameters.put("balanceAmount", account.getBalanceAmount());
        parameters.put("statusType", account.getStatusType());
        parameters.put("openingDate", account.getOpeningDate());
        return parameters;
    }

    /** Maps a row of SIMU.T_SIMU_ACCOUNT to the DTO. */
    static AccountDTO toAccount(Map<String, Object> row) {
        AccountDTO account = new AccountDTO();
        account.setAccountId((String) row.get("ACCOUNT_ID"));
        account.setHolderName((String) row.get("HOLDER_NAME"));
        account.setCurrencyCode((String) row.get("CURRENCY_CODE"));
        account.setBalanceAmount((BigDecimal) row.get("BALANCE_AMOUNT"));
        account.setStatusType((String) row.get("STATUS_TYPE"));
        account.setOpeningDate(toLocalDate(row.get("OPENING_DATE")));
        return account;
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof java.sql.Date) {
            return ((java.sql.Date) value).toLocalDate();
        }
        return (LocalDate) value;
    }
}
