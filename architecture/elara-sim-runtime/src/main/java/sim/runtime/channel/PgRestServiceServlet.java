package sim.runtime.channel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * {@code POST /APX_Runtime_Online/PGRestService}: the entry point of the APX local environment
 * (APX CLI, pags. 142-146). The transaction is selected with the headers {@code logical-transaction-code},
 * {@code version-code} and {@code country-code}; the body carries the input parameters by name.
 */
public class PgRestServiceServlet extends HttpServlet {

    public static final String PATH = "/PGRestService";

    private static final long serialVersionUID = 1L;

    private final transient TransactionExecutor executor;
    private final String corsOrigin;

    public PgRestServiceServlet(TransactionExecutor executor, String corsOrigin) {
        this.executor = executor;
        this.corsOrigin = corsOrigin == null || corsOrigin.isBlank() ? null : corsOrigin;
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, String> headers = new LinkedHashMap<>();
        for (String name : Collections.list(req.getHeaderNames())) {
            headers.put(name, req.getHeader(name));
        }
        String body = new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        ChannelResponse response = executor.execute(new ChannelRequest(headers, body));
        cors(resp);
        resp.setStatus(response.status());
        response.headers().forEach(resp::setHeader);
        resp.setContentType("application/json");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.getWriter().write(response.body());
    }

    @Override
    protected void doOptions(HttpServletRequest req, HttpServletResponse resp) {
        cors(resp);
        resp.setHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
        resp.setHeader("Access-Control-Allow-Headers", "*");
        resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setStatus(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
        resp.setContentType("text/plain");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.getWriter().write("PGRestService solo acepta POST con las cabeceras logical-transaction-code, "
                + "version-code y country-code.");
    }

    private void cors(HttpServletResponse resp) {
        if (corsOrigin != null) {
            resp.setHeader("Access-Control-Allow-Origin", corsOrigin);
            resp.setHeader("Access-Control-Expose-Headers", "Return-Code, Request-Id");
        }
    }
}
