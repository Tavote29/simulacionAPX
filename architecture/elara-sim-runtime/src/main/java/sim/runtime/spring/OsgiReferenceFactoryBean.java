package sim.runtime.spring;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import org.osgi.framework.BundleContext;
import org.osgi.framework.Constants;
import org.osgi.framework.FrameworkUtil;
import org.osgi.framework.InvalidSyntaxException;
import org.osgi.util.tracker.ServiceTracker;
import org.springframework.beans.factory.BeanClassLoaderAware;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.InitializingBean;

/**
 * Bean behind {@code <osgi:reference id=".." interface=".." bean-name=".."/>}: a proxy that looks the OSGi service
 * up on every call and waits for it up to {@code timeout} ms (as Spring DM did). Thanks to it, a library keeps
 * working while the bundle it depends on is being redeployed.
 */
public class OsgiReferenceFactoryBean implements FactoryBean<Object>, InitializingBean, DisposableBean,
        BeanClassLoaderAware {

    /** Service property with the bean name, used by {@code bean-name} (same name Spring DM used). */
    public static final String BEAN_NAME_PROPERTY = "org.springframework.osgi.bean.name";

    private BundleContext bundleContext;
    private String interfaceName;
    private String beanName;
    private String filter;
    private long timeout = 10_000L;
    private ClassLoader beanClassLoader;

    private Class<?> serviceInterface;
    private ServiceTracker<Object, Object> tracker;
    private Object proxy;

    @Override
    public void afterPropertiesSet() throws InvalidSyntaxException {
        serviceInterface = loadInterface(interfaceName, beanClassLoader);
        StringBuilder ldap = new StringBuilder("(&(").append(Constants.OBJECTCLASS).append('=')
                .append(interfaceName).append(')');
        if (beanName != null && !beanName.isBlank()) {
            ldap.append('(').append(BEAN_NAME_PROPERTY).append('=').append(beanName).append(')');
        }
        if (filter != null && !filter.isBlank()) {
            ldap.append(filter);
        }
        ldap.append(')');
        tracker = new ServiceTracker<>(bundleContext, FrameworkUtil.createFilter(ldap.toString()), null);
        tracker.open();
        proxy = Proxy.newProxyInstance(serviceInterface.getClassLoader(), new Class<?>[] {serviceInterface},
                new ServiceInvocationHandler());
    }

    /** Loads the interface with the library's class loader, or with the runtime's if the library does not import it. */
    static Class<?> loadInterface(String name, ClassLoader preferred) {
        try {
            return Class.forName(name, false, preferred);
        } catch (ClassNotFoundException | NoClassDefFoundError e) {
            try {
                return Class.forName(name, false, OsgiReferenceFactoryBean.class.getClassLoader());
            } catch (ClassNotFoundException e2) {
                throw new IllegalStateException("Interface " + name + " not found: is the bundle that exports it "
                        + "deployed and does this bundle import its package?", e2);
            }
        }
    }

    private final class ServiceInvocationHandler implements InvocationHandler {
        @Override
        public Object invoke(Object self, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> "OSGi reference to " + interfaceName;
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    default -> method.invoke(this, args);
                };
            }
            Object service = tracker.waitForService(timeout);
            if (service == null) {
                throw new ServiceUnavailableException("No OSGi service " + interfaceName
                        + (beanName == null || beanName.isBlank() ? "" : " (bean-name " + beanName + ")")
                        + " after " + timeout + " ms: is the bundle that publishes it deployed and active?");
            }
            try {
                return method.invoke(service, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }

    @Override
    public Object getObject() {
        return proxy;
    }

    @Override
    public Class<?> getObjectType() {
        return serviceInterface;
    }

    @Override
    public void destroy() {
        if (tracker != null) {
            tracker.close();
        }
    }

    public void setBundleContext(BundleContext bundleContext) {
        this.bundleContext = bundleContext;
    }

    public void setInterfaceName(String interfaceName) {
        this.interfaceName = interfaceName;
    }

    public void setBeanName(String beanName) {
        this.beanName = beanName;
    }

    public void setFilter(String filter) {
        this.filter = filter;
    }

    public void setTimeout(long timeout) {
        this.timeout = timeout;
    }

    @Override
    public void setBeanClassLoader(ClassLoader classLoader) {
        this.beanClassLoader = classLoader;
    }
}
