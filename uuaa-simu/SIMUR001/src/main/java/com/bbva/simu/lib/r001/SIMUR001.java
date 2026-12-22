package com.bbva.simu.lib.r001;

import java.util.List;

import com.bbva.simu.dto.accounts.AccountDTO;

/**
 * Accounts library (SIMU). One method per operation; every method starts with "execute"
 * (General, pags. 38-39) and only uses DTOs and simple types (Patrones y antipatrones, pag. 24).
 * Errors are reported with advices, never with exceptions (Patrones y antipatrones, pag. 6).
 */
public interface SIMUR001 {

    /**
     * Gets an account by its identifier.
     *
     * @param accountId account identifier
     * @return the account, or null with the advice SIMU00000001 if it does not exist
     */
    AccountDTO executeGetAccount(String accountId);

    /**
     * Lists every account, ordered by identifier.
     *
     * @return the accounts (empty if there are none)
     */
    List<AccountDTO> executeListAccounts();

    /**
     * Opens an account. Defaults: currency from the configuration, status ACTIVE, balance 0, opening date today.
     *
     * @param account the new account
     * @return the account as stored, or null with the advice SIMU00000002 (it already exists) or SIMU00000003
     *         (invalid field)
     */
    AccountDTO executeCreateAccount(AccountDTO account);

    /**
     * Changes the holder name and/or the status of an account (null fields are kept).
     *
     * @param changes account identifier and the fields to change
     * @return the account as stored, or null with the advice SIMU00000001 (it does not exist) or SIMU00000003
     *         (invalid field)
     */
    AccountDTO executeUpdateAccount(AccountDTO changes);

    /**
     * Deletes an account whose balance is zero. Adds SIMU00000001 if it does not exist and SIMU00000004 if it still
     * has a balance.
     *
     * @param accountId account identifier
     */
    void executeDeleteAccount(String accountId);

    /**
     * Gets a count  by statusType
     * @param statusType a string that indicates its status
     * @return a count by status
     */
    Long executeGetAccountCountByStatus(String statusType);
}
