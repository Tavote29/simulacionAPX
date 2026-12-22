package com.bbva.simu;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bbva.elara.domain.transaction.Advice;
import com.bbva.elara.domain.transaction.Severity;
import com.bbva.simu.lib.r001.SIMUR001;

/**
 * Deletes an account whose balance is zero.
 */
public class SIMUT00501MXTransaction extends AbstractSIMUT00501MXTransaction {

    private static final Logger LOGGER = LoggerFactory.getLogger(SIMUT00501MXTransaction.class);

    /** Advice of SIMUR001: the account does not exist. */
    private static final String ACCOUNT_NOT_FOUND = "SIMU00000001";

    @Override
    public void execute() {
        SIMUR001 simuR001 = this.getServiceLibrary(SIMUR001.class);
        String accountId = this.getAccountid();
        LOGGER.info("Deleting account {}", accountId);

        simuR001.executeDeleteAccount(accountId);

        Advice advice = this.getAdvice();
        if (advice == null) {
            this.setSeverity(Severity.OK);
        } else if (ACCOUNT_NOT_FOUND.equals(advice.getCode())) {
            this.setSeverity(Severity.RESOURCE_NOT_FOUND_ENR);
        } else {
            this.setSeverity(Severity.ENR);
        }
    }
}
