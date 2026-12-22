/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.domain.transaction;

import java.util.Arrays;

/**
 * Advice (error or warning) added with {@code addAdvice} by a transaction or a library (APX Online, pag. 42).
 * The description comes from the error table unless it was given with {@code addAdviceWithDescription}.
 */
public class Advice {

    private final String code;
    private final Object[] arguments;
    private String description;
    private AdviceType type = AdviceType.ERROR;

    public Advice(String code) {
        this(code, null, new Object[0]);
    }

    public Advice(String code, String description, Object... arguments) {
        this.code = code;
        this.description = description;
        this.arguments = arguments == null ? new Object[0] : arguments.clone();
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Object[] getArguments() {
        return arguments.clone();
    }

    public AdviceType getType() {
        return type;
    }

    public void setType(AdviceType type) {
        this.type = type;
    }

    @Override
    public String toString() {
        return "Advice{code='" + code + "', description='" + description + "', arguments="
                + Arrays.toString(arguments) + "}";
    }
}
