package com.bbva.simu;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bbva.elara.domain.transaction.Severity;
import com.bbva.simu.dto.accounts.AccountDTO;
import com.bbva.simu.lib.r001.SIMUR001;

/**
 * Opens an account.
 */
public class SIMUT00301MXTransaction extends AbstractSIMUT00301MXTransaction {

    private static final Logger LOGGER = LoggerFactory.getLogger(SIMUT00301MXTransaction.class);

    /**
     * Any advice of the library (duplicated identifier, invalid field) rejects the request without rollback:
     * nothing was written.
     */
    @Override
    public void execute() {
        SIMUR001 simuR001 = this.getServiceLibrary(SIMUR001.class);
        AccountDTO account = this.getAccount();
        LOGGER.info("Opening account {}", account.getAccountId());

        AccountDTO created = simuR001.executeCreateAccount(account);

        if (this.getAdvice() == null) {
            this.setAccount(created);
            this.setSeverity(Severity.OK);
        } else {
            this.setSeverity(Severity.ENR);
        }
    }
}
