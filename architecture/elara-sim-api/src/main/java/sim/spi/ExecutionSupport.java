package sim.spi;

/**
 * Simulator SPI (not part of APX): what the runtime offers to a running transaction or library.
 * Unit tests do not have it; they override {@code getServiceLibrary} and {@code getProperty} instead.
 */
public interface ExecutionSupport {

    /** OSGi service published by a library ({@code <osgi:service>}) for the given interface. */
    <T> T getServiceLibrary(Class<T> serviceInterface);

    /** Application configuration property of the transaction's UUAA. */
    String getProperty(String key);
}
