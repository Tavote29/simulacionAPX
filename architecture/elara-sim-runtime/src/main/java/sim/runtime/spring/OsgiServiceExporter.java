package sim.runtime.spring;

import java.util.Hashtable;

import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;
import org.springframework.beans.factory.BeanClassLoaderAware;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;

/**
 * Bean behind {@code <osgi:service id=".." ref=".." interface=".."/>}: publishes the referenced bean as an OSGi
 * service of the library's bundle; it is withdrawn when the bundle stops.
 */
public class OsgiServiceExporter implements InitializingBean, DisposableBean, BeanFactoryAware,
        BeanClassLoaderAware {

    private BundleContext bundleContext;
    private String targetBeanName;
    private String interfaceName;
    private BeanFactory beanFactory;
    private ClassLoader beanClassLoader;
    private ServiceRegistration<?> registration;

    @Override
    public void afterPropertiesSet() {
        Class<?> serviceInterface = OsgiReferenceFactoryBean.loadInterface(interfaceName, beanClassLoader);
        Object target = beanFactory.getBean(targetBeanName);
        if (!serviceInterface.isInstance(target)) {
            throw new IllegalStateException("The bean " + targetBeanName + " (" + target.getClass().getName()
                    + ") does not implement " + interfaceName);
        }
        Hashtable<String, Object> properties = new Hashtable<>();
        properties.put(OsgiReferenceFactoryBean.BEAN_NAME_PROPERTY, targetBeanName);
        registration = bundleContext.registerService(interfaceName, target, properties);
    }

    @Override
    public void destroy() {
        if (registration != null) {
            try {
                registration.unregister();
            } catch (IllegalStateException alreadyUnregistered) {
                // The framework already removed it while stopping the bundle.
            }
            registration = null;
        }
    }

    public String getInterfaceName() {
        return interfaceName;
    }

    public void setBundleContext(BundleContext bundleContext) {
        this.bundleContext = bundleContext;
    }

    public void setTargetBeanName(String targetBeanName) {
        this.targetBeanName = targetBeanName;
    }

    public void setInterfaceName(String interfaceName) {
        this.interfaceName = interfaceName;
    }

    @Override
    public void setBeanFactory(BeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    @Override
    public void setBeanClassLoader(ClassLoader classLoader) {
        this.beanClassLoader = classLoader;
    }
}
