package com.bbva.simu;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bbva.elara.domain.transaction.Advice;
import com.bbva.elara.domain.transaction.Severity;
import com.bbva.simu.dto.accounts.AccountDTO;
import com.bbva.simu.lib.r001.SIMUR001;

/**
 * Changes the holder name and/or the status of an account.
 */
public class SIMUT00401MXTransaction extends AbstractSIMUT00401MXTransaction {

    private static final Logger LOGGER = LoggerFactory.getLogger(SIMUT00401MXTransaction.class);

    /** Advice of SIMUR001: the account does not exist. */
    private static final String ACCOUNT_NOT_FOUND = "SIMU00000001";

    @Override
    public void execute() {
        SIMUR001 simuR001 = this.getServiceLibrary(SIMUR001.class);
        AccountDTO changes = new AccountDTO();
        changes.setAccountId(this.getAccountid());
        changes.setHolderName(this.getHoldername());
        changes.setStatusType(this.getStatustype());
        LOGGER.info("Updating account {}", changes.getAccountId());

        AccountDTO updated = simuR001.executeUpdateAccount(changes);

        Advice advice = this.getAdvice();
        if (advice == null) {
            this.setAccount(updated);
            this.setSeverity(Severity.OK);
        } else if (ACCOUNT_NOT_FOUND.equals(advice.getCode())) {
            this.setSeverity(Severity.RESOURCE_NOT_FOUND_ENR);
        } else {
            this.setSeverity(Severity.ENR);
        }
    }
}
