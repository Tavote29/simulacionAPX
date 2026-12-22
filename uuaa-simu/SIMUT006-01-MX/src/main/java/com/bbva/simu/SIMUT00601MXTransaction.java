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
public class SIMUT00601MXTransaction extends AbstractSIMUT00601MXTransaction {

    private static final Logger LOGGER = LoggerFactory.getLogger(SIMUT00601MXTransaction.class);

    /** Advice of SIMUR001: the account does not exist. */
    private static final String ACCOUNT_NOT_FOUND = "SIMU00000001";

    @Override
    public void execute() {
        SIMUR001 simur001 = this.getServiceLibrary(SIMUR001.class);
        String statusType = this.getStatustype();
        LOGGER.info("Getting status {}", statusType);

        Long accountNumber = simur001.executeGetAccountCountByStatus(statusType);

        Advice advice = this.getAdvice();
        if (advice == null){
            this.setAccountsnumber(accountNumber);
            this.setSeverity(Severity.OK);
        } else {
            this.setSeverity(Severity.ENR);
        }
    }

    /**
     * Calls the library and decides the severity with the advices it left.
     */

}
