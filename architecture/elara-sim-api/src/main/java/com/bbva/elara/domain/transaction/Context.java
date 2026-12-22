/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.domain.transaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.bbva.elara.domain.transaction.request.header.CommonRequestHeader;

import sim.spi.ExecutionSupport;

/**
 * Execution context of one transaction: input and output parameters, advice list, severity and header.
 * Unit tests create it empty ({@code new Context()}), as in Arquitectura, pags. 169 and 193.
 */
public class Context {

    private final Map<String, Object> parameters = new LinkedHashMap<>();
    private final Map<String, Object> outputParameters = new LinkedHashMap<>();
    private final List<Advice> adviceList = new ArrayList<>();
    private Severity severity;
    private CommonRequestHeader requestHeader = new CommonRequestHeader();
    private ExecutionSupport executionSupport;

    public Map<String, Object> getParameters() {
        return parameters;
    }

    public Map<String, Object> getOutputParameters() {
        return outputParameters;
    }

    public List<Advice> getAdviceList() {
        return Collections.unmodifiableList(adviceList);
    }

    public void addAdvice(Advice advice) {
        adviceList.add(advice);
    }

    /** Last advice added, or {@code null} if there is none. */
    public Advice getAdvice() {
        return adviceList.isEmpty() ? null : adviceList.get(adviceList.size() - 1);
    }

    public Severity getSeverity() {
        return severity;
    }

    public void setSeverity(Severity severity) {
        this.severity = severity;
    }

    public CommonRequestHeader getRequestHeader() {
        return requestHeader;
    }

    public void setRequestHeader(CommonRequestHeader requestHeader) {
        this.requestHeader = requestHeader;
    }

    /** Simulator only: services the runtime offers to the execution (null in unit tests). */
    public ExecutionSupport getExecutionSupport() {
        return executionSupport;
    }

    public void setExecutionSupport(ExecutionSupport executionSupport) {
        this.executionSupport = executionSupport;
    }
}
