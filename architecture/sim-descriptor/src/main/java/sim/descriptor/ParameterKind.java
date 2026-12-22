package sim.descriptor;

/** Tag of a parameter in the descriptor ({@code apx add in --tag}, APX CLI pag. 103). */
public enum ParameterKind {
    /** Simple field: String, Long or Double. */
    PARAMETER,
    /** One object of a DTO class that lives in a DTO project. */
    DTO,
    /** List of objects of a DTO class. */
    LIST
}
