package com.bbva.simu;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bbva.elara.domain.transaction.Severity;
import com.bbva.simu.dto.accounts.AccountDTO;
import com.bbva.simu.lib.r001.SIMUR001;

/**
 * Lists every account.
 */
public class SIMUT00201MXTransaction extends AbstractSIMUT00201MXTransaction {

    private static final Logger LOGGER = LoggerFactory.getLogger(SIMUT00201MXTransaction.class);

    @Override
    public void execute() {
        SIMUR001 simuR001 = this.getServiceLibrary(SIMUR001.class);
        List<AccountDTO> accounts = simuR001.executeListAccounts();
        LOGGER.info("{} accounts listed", accounts.size());
        if (this.getAdvice() == null) {
            this.setAccountlist(accounts);
            this.setSeverity(Severity.OK);
        } else {
            this.setSeverity(Severity.ENR);
        }
    }
}
