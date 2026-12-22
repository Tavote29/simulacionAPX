package sim.runtime.spring;

/** No OSGi service matched an {@code <osgi:reference>} (or a {@code getServiceLibrary}) within the timeout. */
public class ServiceUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ServiceUnavailableException(String message) {
        super(message);
    }
}
