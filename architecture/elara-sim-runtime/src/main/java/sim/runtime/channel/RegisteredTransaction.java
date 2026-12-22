package sim.runtime.channel;

import org.osgi.framework.Bundle;

import com.bbva.elara.transaction.AbstractTransaction;
import com.fasterxml.jackson.databind.ObjectMapper;

import sim.descriptor.TransactionDescriptor;

/** A deployed transaction: its descriptor, its class and the bundle it lives in (or the reason it is not usable). */
public record RegisteredTransaction(TransactionDescriptor descriptor, Class<? extends AbstractTransaction> type,
                                    Bundle bundle, ObjectMapper mapper, String error) {

    public boolean usable() {
        return error == null;
    }
}
