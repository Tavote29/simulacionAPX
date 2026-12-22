/*
 * Simulador APX - reimplementacion didactica escrita desde cero a partir de la documentacion de APX.
 * Conserva el nombre de la clase y la firma de los metodos documentados; no es codigo de BBVA.
 */
package com.bbva.elara.domain.transaction.request.header;

import java.util.EnumMap;
import java.util.Map;

import com.bbva.elara.domain.transaction.RequestHeaderParamsName;

/** Header the transaction was invoked with (APX Online, pag. 36). */
public class CommonRequestHeader {

    private final Map<RequestHeaderParamsName, Object> parameters = new EnumMap<>(RequestHeaderParamsName.class);

    /** Returns the header value; the caller casts it to the expected type. */
    public Object getHeaderParameter(RequestHeaderParamsName name) {
        return parameters.get(name);
    }

    /** Used by the architecture when it builds the header. */
    public void setHeaderParameter(RequestHeaderParamsName name, Object value) {
        if (value == null) {
            parameters.remove(name);
        } else {
            parameters.put(name, value);
        }
    }
}
