package sim.descriptor;

import java.util.List;
import java.util.Locale;

/**
 * Transaction descriptor: the API specification of a transaction (General, pag. 91).
 *
 * @param transactionName for example SIMUT001
 * @param application     UUAA, for example SIMU
 * @param version         two digits, for example 01
 * @param country         two letters, for example MX
 * @param language        default language
 * @param description     free text
 * @param paramsIn        input parameters, in order
 * @param paramsOut       output parameters, in order
 */
public record TransactionDescriptor(String transactionName, String application, String version, String country,
                                    String language, String description, List<ParameterDescriptor> paramsIn,
                                    List<ParameterDescriptor> paramsOut) {

    /** Java package of the transaction: {@code com.bbva.[uuaa]} (General, pag. 88). */
    public String javaPackage() {
        return "com.bbva." + application.toLowerCase(Locale.ROOT);
    }

    /** Transaction class: {@code [UUAA]T[CODE][VERSION][COUNTRY]Transaction}, e.g. SIMUT00101MXTransaction. */
    public String transactionClassName() {
        return transactionName + version + country + "Transaction";
    }

    /** Generated abstract class, e.g. AbstractSIMUT00101MXTransaction. */
    public String abstractClassName() {
        return "Abstract" + transactionClassName();
    }

    /** Name of the descriptor file, e.g. SIMUT001-01-MX.xml. */
    public String fileName() {
        return transactionName + "-" + version + "-" + country + ".xml";
    }

    /** Key the runtime uses to find the transaction from the request headers. */
    public String key() {
        return key(transactionName, version, country);
    }

    public static String key(String transactionName, String version, String country) {
        return transactionName + "-" + version + "-" + country;
    }
}
