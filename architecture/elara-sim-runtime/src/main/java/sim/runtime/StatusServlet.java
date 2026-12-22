package sim.runtime;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.osgi.framework.BundleContext;

import sim.runtime.channel.TransactionRegistry;
import sim.runtime.spring.ExtenderState;

/**
 * {@code GET /APX_Runtime_Online/system/status}: bundles, Spring contexts of the libraries and registered
 * transactions, as JSON.
 */
class StatusServlet extends HttpServlet {

    static final String PATH = "/system/status";

    private static final long serialVersionUID = 1L;

    private final transient BundleContext context;
    private final transient ExtenderState extenderState;
    private final transient TransactionRegistry registry;

    StatusServlet(BundleContext context, ExtenderState extenderState, TransactionRegistry registry) {
        this.context = context;
        this.extenderState = extenderState;
        this.registry = registry;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String json = StatusReport.toJson(StatusReport.snapshot(context.getBundles()), extenderState.snapshot(),
                registry.snapshot());
        resp.setStatus(HttpServletResponse.SC_OK);
        resp.setContentType("application/json");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.getWriter().write(json);
    }
}
