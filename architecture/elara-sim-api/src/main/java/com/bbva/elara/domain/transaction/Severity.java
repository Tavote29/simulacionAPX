/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.domain.transaction;

/**
 * Severity of a transaction execution (APX Online, pags. 42-44).
 *
 * <p>Only the transaction sets it, with {@code setSeverity}. {@link #ERROR} is reserved for the architecture.</p>
 */
public enum Severity {
    /** Accepted. */
    OK("00", 200, false),
    /** Accepted with a warning advice. */
    WARN("04", 200, false),
    /** Rejected with an error code, without rollback. */
    ENR("06", 409, false),
    /** Rejected with an error code, with rollback. */
    EWR("08", 409, true),
    /** Fatal error. Architecture only: applications cannot use it. */
    ERROR("12", 500, true),
    /** Resource not found, without rollback. */
    RESOURCE_NOT_FOUND_ENR("64", 404, false),
    /** Resource not found, with rollback. */
    RESOURCE_NOT_FOUND_EWR("84", 404, true);

    private final String returnCode;
    private final int httpStatus;
    private final boolean rollback;

    Severity(String returnCode, int httpStatus, boolean rollback) {
        this.returnCode = returnCode;
        this.httpStatus = httpStatus;
        this.rollback = rollback;
    }

    /** Value sent in the {@code Return-Code} response header. */
    public String getReturnCode() {
        return returnCode;
    }

    /** HTTP status the architecture answers with. */
    public int getHttpStatus() {
        return httpStatus;
    }

    /** Whether the architecture undoes the transactional accesses (database) of the execution. */
    public boolean isRollback() {
        return rollback;
    }
}
