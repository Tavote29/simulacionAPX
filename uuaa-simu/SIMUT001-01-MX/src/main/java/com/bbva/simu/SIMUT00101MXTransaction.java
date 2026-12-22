package com.bbva.simu;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bbva.elara.domain.transaction.Advice;
import com.bbva.elara.domain.transaction.Severity;
import com.bbva.simu.dto.accounts.AccountDTO;
import com.bbva.simu.lib.r001.SIMUR001;

/**
 * Gets an account by its identifier.
 */
public class SIMUT00101MXTransaction extends AbstractSIMUT00101MXTransaction {

    private static final Logger LOGGER = LoggerFactory.getLogger(SIMUT00101MXTransaction.class);

    /** Advice of SIMUR001: the account does not exist. */
    private static final String ACCOUNT_NOT_FOUND = "SIMU00000001";

    /**
     * Calls the library and decides the severity with the advices it left.
     */
    @Override
    public void execute() {
        SIMUR001 simuR001 = this.getServiceLibrary(SIMUR001.class);
        String accountId = this.getAccountid();
        LOGGER.info("Getting account {}", accountId);

        AccountDTO account = simuR001.executeGetAccount(accountId);

        Advice advice = this.getAdvice();
        if (advice == null) {
            this.setAccount(account);
            this.setSeverity(Severity.OK);
        } else if (ACCOUNT_NOT_FOUND.equals(advice.getCode())) {
            this.setSeverity(Severity.RESOURCE_NOT_FOUND_ENR);
        } else {
            this.setSeverity(Severity.ENR);
        }
    }
}
