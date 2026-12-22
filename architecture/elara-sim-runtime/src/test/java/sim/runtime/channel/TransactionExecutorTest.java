package sim.runtime.channel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.wiring.BundleWiring;

import com.bbva.elara.domain.transaction.Severity;
import com.bbva.elara.transaction.AbstractTransaction;
import com.bbva.elara.utility.jdbc.JdbcUtils;

import sim.descriptor.ParameterDescriptor;
import sim.descriptor.ParameterKind;
import sim.descriptor.TransactionDescriptor;
import sim.runtime.db.Database;
import sim.runtime.jdbc.JdbcUtilsImpl;
import sim.runtime.jdbc.SqlCatalog;

/**
 * Execution stack of the channel against a real (in-memory) H2 database: the severity decides commit or rollback,
 * as in APX Online, pag. 43 (ENR "without rollback", EWR "with rollback").
 */
class TransactionExecutorTest {

    /** Shared with the sample transactions, which write before deciding their severity. */
    static JdbcUtils jdbcUtils;

    @TempDir
    Path config;

    private Database database;
    private TransactionExecutor executor;
    private final Map<String, RegisteredTransaction> deployed = new HashMap<>();

    // ------------------------------------------------------------------ sample transactions

    public static class OkTransaction extends AbstractTransaction {
        @Override
        public void execute() {
            jdbcUtils.update("value.set", Map.of("value", 1));
            addParameter("result", "done");
            setSeverity(Severity.OK);
        }
    }

    public static class EnrTransaction extends AbstractTransaction {
        @Override
        public void execute() {
            jdbcUtils.update("value.set", Map.of("value", 2));
            addAdvice("SIMU00000001", "x");
            setSeverity(Severity.ENR);
        }
    }

    public static class EwrTransaction extends AbstractTransaction {
        @Override
        public void execute() {
            jdbcUtils.update("value.set", Map.of("value", 3));
            addAdvice("SIMU00000001", "x");
            setSeverity(Severity.EWR);
        }
    }

    public static class FailingTransaction extends AbstractTransaction {
        @Override
        public void execute() {
            jdbcUtils.update("value.set", Map.of("value", 4));
            throw new IllegalStateException("boom");
        }
    }

    public static class ErrorSeverityTransaction extends AbstractTransaction {
        @Override
        public void execute() {
            jdbcUtils.update("value.set", Map.of("value", 5));
            setSeverity(Severity.ERROR);
        }
    }

    public static class NoSeverityTransaction extends AbstractTransaction {
        @Override
        public void execute() {
            addAdvice("SIMU00000001", "y");
        }
    }

    // ------------------------------------------------------------------ setup

    @BeforeEach
    void setUp() throws Exception {
        Path db = Files.createDirectories(config.resolve("db"));
        Files.writeString(db.resolve("schema.sql"), "CREATE SCHEMA SIMU; CREATE TABLE SIMU.T_VALUE (ID INT PRIMARY KEY, "
                + "AMOUNT INT NOT NULL);", StandardCharsets.UTF_8);
        Files.writeString(db.resolve("data.sql"), "INSERT INTO SIMU.T_VALUE VALUES (1, 0);", StandardCharsets.UTF_8);
        Files.writeString(config.resolve("advices-SIMU.properties"), "SIMU00000001=Aviso {0}\n", StandardCharsets.UTF_8);
        database = Database.inMemory("executor" + System.nanoTime(), db);
        jdbcUtils = new JdbcUtilsImpl(SqlCatalog.load("sql-TEST.properties", new ByteArrayInputStream((
                "value.set=SIMU;UPDATE SIMU.T_VALUE SET AMOUNT = :value WHERE ID = 1\n"
                + "value.get=SIMU;SELECT AMOUNT FROM SIMU.T_VALUE WHERE ID = 1\n").getBytes(StandardCharsets.UTF_8))),
                database.dataSource());
        executor = new TransactionExecutor(deployed::get, new AdviceTable(config), database.transactionManager(),
                config);

        deploy("SIMUT901", OkTransaction.class);
        deploy("SIMUT902", EnrTransaction.class);
        deploy("SIMUT903", EwrTransaction.class);
        deploy("SIMUT904", FailingTransaction.class);
        deploy("SIMUT905", ErrorSeverityTransaction.class);
        deploy("SIMUT906", NoSeverityTransaction.class);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    private void deploy(String name, Class<? extends AbstractTransaction> type) {
        TransactionDescriptor descriptor = new TransactionDescriptor(name, "SIMU", "01", "MX", "ES", "",
                List.of(new ParameterDescriptor(1, "accountId", ParameterKind.PARAMETER, "String", 10, false, null)),
                List.of(new ParameterDescriptor(1, "result", ParameterKind.PARAMETER, "String", 0, false, null)));
        Bundle bundle = mock(Bundle.class);
        BundleWiring wiring = mock(BundleWiring.class);
        when(bundle.adapt(BundleWiring.class)).thenReturn(wiring);
        when(wiring.getClassLoader()).thenReturn(getClass().getClassLoader());
        when(bundle.getBundleContext()).thenReturn(mock(BundleContext.class));
        deployed.put(descriptor.key(), new RegisteredTransaction(descriptor, type, bundle, Json.newMapper(), null));
    }

    private ChannelResponse call(String transaction, String body) {
        return executor.execute(new ChannelRequest(Map.of("logical-transaction-code", transaction,
                "version-code", "01", "country-code", "MX", "request-id", "test-" + transaction), body));
    }

    private int storedValue() {
        return jdbcUtils.queryForInt("value.get", new HashMap<>());
    }

    // ------------------------------------------------------------------ tests

    @Test
    void okCommitsAndAnswers200() {
        ChannelResponse response = call("SIMUT901", "{}");
        assertEquals(200, response.status());
        assertEquals("00", response.headers().get("Return-Code"));
        assertEquals("test-SIMUT901", response.headers().get("Request-Id"));
        assertEquals("{\"data\":{\"result\":\"done\"}}", response.body());
        assertEquals(1, storedValue());
    }

    @Test
    void enrRejectsWithoutRollback() {
        ChannelResponse response = call("SIMUT902", "{}");
        assertEquals(409, response.status());
        assertEquals("06", response.headers().get("Return-Code"));
        assertTrue(response.body().contains("\"description\":\"Aviso x\""));
        assertEquals(2, storedValue(), "ENR keeps what was written");
    }

    @Test
    void ewrRejectsWithRollback() {
        ChannelResponse response = call("SIMUT903", "{}");
        assertEquals(409, response.status());
        assertEquals("08", response.headers().get("Return-Code"));
        assertEquals(0, storedValue(), "EWR undoes what was written");
    }

    @Test
    void anUnhandledExceptionIsAnArchitectureErrorWithRollback() {
        ChannelResponse response = call("SIMUT904", "{}");
        assertEquals(500, response.status());
        assertEquals("12", response.headers().get("Return-Code"));
        assertTrue(response.body().contains("ARQ00000007"));
        assertTrue(response.body().contains("boom"));
        assertEquals(0, storedValue());
    }

    @Test
    void severityErrorIsRejectedForApplications() {
        ChannelResponse response = call("SIMUT905", "{}");
        assertEquals(500, response.status());
        assertTrue(response.body().contains("ARQ00000008"));
        assertEquals(0, storedValue());
    }

    @Test
    void withoutSeverityTheResultIsOkAndTheAdvicesAreSent() {
        ChannelResponse response = call("SIMUT906", "{}");
        assertEquals(200, response.status());
        assertEquals("00", response.headers().get("Return-Code"));
        assertTrue(response.body().contains("\"advices\""));
    }

    @Test
    void preActionsRejectBadRequestsBeforeExecuting() {
        ChannelResponse tooLong = call("SIMUT901", "{\"accountId\":\"01234567890\"}");
        assertEquals(409, tooLong.status());
        assertTrue(tooLong.body().contains("ARQ00000005"));

        ChannelResponse notJson = call("SIMUT901", "[1,2]");
        assertTrue(notJson.body().contains("ARQ00000003"));

        ChannelResponse unknown = call("SIMUT999", "{}");
        assertEquals(404, unknown.status());
        assertEquals("64", unknown.headers().get("Return-Code"));

        ChannelResponse noHeaders = executor.execute(new ChannelRequest(Map.of(), "{}"));
        assertEquals(409, noHeaders.status());
        assertTrue(noHeaders.body().contains("logical-transaction-code"));
        assertEquals(0, storedValue(), "nothing was executed");
    }
}
