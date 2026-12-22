package sim.spi;

import com.bbva.elara.transaction.AbstractTransaction;

/**
 * Simulator SPI (not part of APX): OSGi service a transaction bundle publishes when its activator starts, so the
 * runtime can create one instance of the transaction per request.
 */
public final class TransactionProvider {

    private final Class<? extends AbstractTransaction> transactionClass;

    public TransactionProvider(Class<? extends AbstractTransaction> transactionClass) {
        this.transactionClass = transactionClass;
    }

    public Class<? extends AbstractTransaction> getTransactionClass() {
        return transactionClass;
    }
}
