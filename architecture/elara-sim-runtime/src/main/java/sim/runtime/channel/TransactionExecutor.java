package sim.runtime.channel;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.osgi.framework.wiring.BundleWiring;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import com.bbva.elara.domain.transaction.Advice;
import com.bbva.elara.domain.transaction.Context;
import com.bbva.elara.domain.transaction.RequestHeaderParamsName;
import com.bbva.elara.domain.transaction.Severity;
import com.bbva.elara.domain.transaction.ThreadContext;
import com.bbva.elara.domain.transaction.request.header.CommonRequestHeader;
import com.bbva.elara.transaction.AbstractTransaction;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import sim.runtime.config.ApplicationConfigurationServiceImpl;

/**
 * Execution stack of the channel: pre-actions (request id, headers, transaction lookup, input validation),
 * execution inside a database transaction, and post-actions (severity to Return-Code and HTTP status, commit or
 * rollback, log).
 */
public final class TransactionExecutor {

    public static final String HEADER_TRANSACTION = "logical-transaction-code";
    public static final String HEADER_VERSION = "version-code";
    public static final String HEADER_COUNTRY = "country-code";
    public static final String HEADER_REQUEST_ID = "request-id";

    private static final Logger LOGGER = LoggerFactory.getLogger(TransactionExecutor.class);
    private static final String SEVERITY_ERROR_MARKER = "Severity.ERROR is reserved";

    private final TransactionLookup registry;
    private final AdviceTable advices;
    private final PlatformTransactionManager transactionManager;
    private final Path configDir;
    private final ObjectMapper plainMapper = Json.newMapper();

    /** Finds a deployed transaction by key (the registry; a map in tests). */
    @FunctionalInterface
    public interface TransactionLookup {
        RegisteredTransaction find(String key);
    }

    public TransactionExecutor(TransactionLookup registry, AdviceTable advices,
                               PlatformTransactionManager transactionManager, Path configDir) {
        this.registry = registry;
        this.advices = advices;
        this.transactionManager = transactionManager;
        this.configDir = configDir;
    }

    public ChannelResponse execute(ChannelRequest request) {
        long start = System.nanoTime();
        String requestId = request.header(HEADER_REQUEST_ID) != null ? request.header(HEADER_REQUEST_ID)
                : UUID.randomUUID().toString();
        String transactionCode = request.header(HEADER_TRANSACTION);
        String version = request.header(HEADER_VERSION);
        String country = request.header(HEADER_COUNTRY);
        String key = transactionCode + "-" + version + "-" + country;

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Request-Id", requestId);
        ChannelResponse response;
        try {
            for (String required : List.of(HEADER_TRANSACTION, HEADER_VERSION, HEADER_COUNTRY)) {
                if (request.header(required) == null) {
                    throw new ArchitectureRejection(Severity.ENR, "ARQ00000001", required);
                }
            }
            headers.put("Logical-Transaction-Code", transactionCode);
            headers.put("Version-Code", version);
            headers.put("Country-Code", country);
            RegisteredTransaction transaction = registry.find(key);
            if (transaction == null) {
                throw new ArchitectureRejection(Severity.RESOURCE_NOT_FOUND_ENR, "ARQ00000002", key);
            }
            response = run(transaction, request, requestId, headers);
        } catch (ArchitectureRejection rejection) {
            Advice advice = new Advice(rejection.adviceCode(), null, rejection.arguments());
            response = respond(rejection.severity(), plainMapper, plainMapper.createObjectNode(), List.of(advice),
                    headers);
        }
        LOGGER.info("[{}] {} -> Return-Code {} HTTP {} ({} ms)", requestId, key,
                response.headers().get("Return-Code"), response.status(), (System.nanoTime() - start) / 1_000_000);
        return response;
    }

    private ChannelResponse run(RegisteredTransaction transaction, ChannelRequest request, String requestId,
                                Map<String, String> headers) throws ArchitectureRejection {
        ObjectMapper mapper = transaction.mapper();
        ClassLoader bundleLoader = transaction.bundle().adapt(BundleWiring.class).getClassLoader();
        JsonNode body = parseBody(request.body(), mapper);
        Map<String, Object> input = ParameterBinder.bindInput(transaction.descriptor(), body, bundleLoader, mapper);

        Context context = new Context();
        context.getParameters().putAll(input);
        context.setRequestHeader(header(request, requestId));
        ExecutionSupportImpl support = new ExecutionSupportImpl(transaction.bundle().getBundleContext(),
                ApplicationConfigurationServiceImpl.forUuaa(configDir, transaction.descriptor().application()));
        context.setExecutionSupport(support);

        AbstractTransaction instance;
        try {
            instance = transaction.type().getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new ArchitectureRejection(Severity.ERROR, "ARQ00000009", transaction.descriptor().key(),
                    e.toString());
        }
        instance.setContext(context);

        TransactionStatus status = transactionManager.getTransaction(new DefaultTransactionDefinition());
        Throwable failure = null;
        Thread thread = Thread.currentThread();
        ClassLoader previousLoader = thread.getContextClassLoader();
        ThreadContext.set(context);
        thread.setContextClassLoader(bundleLoader);
        try {
            instance.execute();
        } catch (RuntimeException | LinkageError | AssertionError e) {
            failure = e;
        } finally {
            ThreadContext.remove();
            thread.setContextClassLoader(previousLoader);
            support.release();
        }

        List<Advice> adviceList = new ArrayList<>(context.getAdviceList());
        Severity severity;
        if (failure != null) {
            severity = Severity.ERROR;
            if (failure instanceof IllegalArgumentException && String.valueOf(failure.getMessage())
                    .startsWith(SEVERITY_ERROR_MARKER)) {
                adviceList.add(new Advice("ARQ00000008"));
                LOGGER.error("[{}] {} tried to set Severity.ERROR", requestId, transaction.descriptor().key());
            } else {
                adviceList.add(new Advice("ARQ00000007", null, failure.toString()));
                LOGGER.error("[{}] Unhandled error in {}", requestId, transaction.descriptor().key(), failure);
            }
        } else if (context.getSeverity() == null) {
            severity = Severity.OK;
            if (!adviceList.isEmpty()) {
                LOGGER.warn("[{}] {} has advices but did not set a severity: OK is assumed. The transaction must "
                        + "decide it with setSeverity (APX Online, pag. 42)", requestId,
                        transaction.descriptor().key());
            }
        } else {
            severity = context.getSeverity();
        }

        if (severity.isRollback()) {
            transactionManager.rollback(status);
        } else {
            try {
                transactionManager.commit(status);
            } catch (RuntimeException e) {
                severity = Severity.ERROR;
                adviceList.add(new Advice("ARQ00000007", null, "commit: " + e.getMessage()));
                LOGGER.error("[{}] Commit failed", requestId, e);
            }
        }
        ObjectNode data = ParameterBinder.bindOutput(transaction.descriptor(), context.getOutputParameters(), mapper);
        return respond(severity, mapper, data, adviceList, headers);
    }

    private static JsonNode parseBody(String body, ObjectMapper mapper) throws ArchitectureRejection {
        if (body == null || body.isBlank()) {
            return mapper.createObjectNode();
        }
        try {
            JsonNode node = mapper.readTree(body);
            if (node == null || !node.isObject()) {
                throw new ArchitectureRejection(Severity.ENR, "ARQ00000003", "se esperaba un objeto {...}");
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new ArchitectureRejection(Severity.ENR, "ARQ00000003", e.getOriginalMessage());
        }
    }

    private static CommonRequestHeader header(ChannelRequest request, String requestId) {
        CommonRequestHeader header = new CommonRequestHeader();
        for (RequestHeaderParamsName name : RequestHeaderParamsName.values()) {
            header.setHeaderParameter(name, request.header(name.getHttpHeader()));
        }
        header.setHeaderParameter(RequestHeaderParamsName.REQUESTID, requestId);
        return header;
    }

    private ChannelResponse respond(Severity severity, ObjectMapper mapper, ObjectNode data, List<Advice> adviceList,
                                    Map<String, String> headers) {
        ObjectNode body = mapper.createObjectNode();
        body.set("data", data);
        if (!adviceList.isEmpty()) {
            ArrayNode array = body.putArray("advices");
            for (Advice advice : adviceList) {
                ObjectNode node = array.addObject();
                node.put("code", advice.getCode());
                node.put("description", advices.describe(advice));
                node.put("type", advice.getType().name());
            }
        }
        Map<String, String> responseHeaders = new LinkedHashMap<>(headers);
        responseHeaders.put("Return-Code", severity.getReturnCode());
        try {
            return new ChannelResponse(severity.getHttpStatus(), responseHeaders, mapper.writeValueAsString(body));
        } catch (JsonProcessingException e) {
            responseHeaders.put("Return-Code", Severity.ERROR.getReturnCode());
            return new ChannelResponse(500, responseHeaders, "{\"data\":{},\"advices\":[{\"code\":\"ARQ00000007\","
                    + "\"description\":\"No se pudo serializar la respuesta\",\"type\":\"ERROR\"}]}");
        }
    }
}
