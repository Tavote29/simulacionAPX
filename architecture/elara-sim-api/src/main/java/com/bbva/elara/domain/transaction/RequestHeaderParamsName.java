/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.domain.transaction;

/**
 * Request header parameters a transaction can read with
 * {@code getRequestHeader().getHeaderParameter(RequestHeaderParamsName.X)} (APX Online, pags. 36-40).
 * The simulator supports a subset; each value keeps the HTTP header it comes from (APX CLI, pags. 142-144).
 */
public enum RequestHeaderParamsName {
    AAP("aap"),
    BRANCHCODE("branch-code"),
    CHANNELCODE("channel-code"),
    COUNTRYCODE("country-code"),
    CURRENCYCODE("currency-code"),
    ENTITYCODE("entity-code"),
    LANGUAGECODE("language-code"),
    OPERATIONDATE("operation-date"),
    OPERATIONTIME("operation-time"),
    OPERATIVEBRANCHCODE("operative-branch-code"),
    OPERATIVEENTITYCODE("operative-entity-code"),
    PRODUCTCODE("product-code"),
    REQUESTID("request-id"),
    USERCODE("user-code");

    private final String httpHeader;

    RequestHeaderParamsName(String httpHeader) {
        this.httpHeader = httpHeader;
    }

    /** Name of the HTTP header this parameter is read from. */
    public String getHttpHeader() {
        return httpHeader;
    }
}
