package sim.runtime.channel;

import com.bbva.elara.domain.transaction.Severity;

/** The architecture rejects the request before executing the transaction (pre-actions). */
public class ArchitectureRejection extends Exception {

    private static final long serialVersionUID = 1L;

    private final transient Severity severity;
    private final String adviceCode;
    private final transient Object[] arguments;

    public ArchitectureRejection(Severity severity, String adviceCode, Object... arguments) {
        super(adviceCode);
        this.severity = severity;
        this.adviceCode = adviceCode;
        this.arguments = arguments;
    }

    public Severity severity() {
        return severity;
    }

    public String adviceCode() {
        return adviceCode;
    }

    public Object[] arguments() {
        return arguments.clone();
    }
}
