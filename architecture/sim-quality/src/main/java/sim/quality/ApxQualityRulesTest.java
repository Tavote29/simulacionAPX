package sim.quality;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import org.junit.BeforeClass;
import org.junit.Test;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaParameterizedType;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.domain.TryCatchBlock;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.EvaluationResult;
import com.tngtech.archunit.library.GeneralCodingRules;

/**
 * APX rules checked on every build of a component. Each rule says where it comes from in the APX documentation.
 *
 * <p>Every rule enumerates what is ALLOWED (allowlist): anything not listed fails. Rules that cannot be automated
 * without false positives (English names, Blob and magic container antipatterns) are in the review checklist of
 * docs/REGLAS.md instead.</p>
 */
public class ApxQualityRulesTest {

    private static Component component;
    private static JavaClasses classes;

    @BeforeClass
    public static void importClasses() {
        component = Component.current();
        Path compiled = Path.of(System.getProperty("user.dir"), "target", "classes");
        classes = Files.isDirectory(compiled) ? new ClassFileImporter().importPath(compiled)
                : new ClassFileImporter().importClasses();
    }

    // ------------------------------------------------------------------ all components

    /** General, pag. 88 (com.bbva.[uuaa]); APX CLI, pag. 67 (DTO); General, pag. 38 (libraries). */
    @Test
    public void classesLiveInTheirApxPackage() {
        assumeTrue("Unknown component " + component.name(), component.type() != Component.Type.UNKNOWN);
        String expected;
        Predicate<String> ok;
        switch (component.type()) {
            case DTO:
                expected = component.rootPackage() + ".dto.<domain>";
                ok = p -> p.startsWith(component.rootPackage() + ".dto.");
                break;
            case LIBRARY:
                expected = component.libraryPackage();
                ok = p -> p.equals(component.libraryPackage());
                break;
            case LIBRARY_IMPL:
                expected = component.libraryPackage() + ".impl";
                ok = p -> p.equals(component.libraryPackage() + ".impl");
                break;
            default:
                expected = component.rootPackage();
                ok = p -> p.equals(component.rootPackage());
        }
        List<String> violations = new ArrayList<>();
        for (JavaClass c : classes) {
            if (!ok.test(c.getPackageName())) {
                violations.add(c.getName() + " is in package " + c.getPackageName());
            }
        }
        assertNoViolations("The classes of " + component.name() + " must be in " + expected
                + " (General, pags. 38 and 88; APX CLI, pag. 67)", violations);
    }

    /** APX Online, pag. 41; Patrones y antipatrones, pag. 2. */
    @Test
    public void noSysoutNorOwnLogs() {
        List<String> violations = new ArrayList<>();
        collect(GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS.evaluate(classes), violations);
        collect(GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING.evaluate(classes), violations);
        for (JavaClass c : classes) {
            for (Dependency d : c.getDirectDependenciesFromSelf()) {
                String target = d.getTargetClass().getPackageName();
                if (target.startsWith("org.apache.log4j") || target.startsWith("org.apache.logging")
                        || target.startsWith("ch.qos.logback") || target.startsWith("org.apache.commons.logging")) {
                    violations.add(d.getDescription());
                }
            }
        }
        assertNoViolations("Logs only through the SLF4J LOGGER: no System.out/System.err/printStackTrace and no "
                + "own logging (APX Online, pag. 41; Patrones y antipatrones, pag. 2)", violations);
    }

    /** Patrones y antipatrones, pags. 6, 10 and 14; APX Online, pag. 44. */
    @Test
    public void onlyCatchableExceptionsAreCaught() {
        List<String> violations = new ArrayList<>();
        for (JavaClass c : classes) {
            for (JavaCodeUnit unit : c.getCodeUnits()) {
                for (TryCatchBlock block : unit.getTryCatchBlocks()) {
                    for (JavaClass caught : block.getCaughtThrowables()) {
                        if (!isCatchable(caught)) {
                            violations.add(unit.getFullName() + " catches " + caught.getName() + " ("
                                    + block.getSourceCodeLocation() + ")");
                        }
                    }
                }
            }
        }
        assertNoViolations("Only the catchable exceptions may be caught: those of com.bbva.apx.exception.*, "
                + "NumberFormatException, RestClientException, HttpStatusCodeException and the application's own. "
                + "Never catch (Exception), catch (RuntimeException) or catch (Throwable): the architecture handles "
                + "them and undoes the database accesses (Patrones y antipatrones, pags. 6, 10 and 14)", violations);
    }

    static boolean isCatchable(JavaClass exception) {
        String name = exception.getName();
        if (name.startsWith("com.bbva.apx.exception.")
                || name.equals("com.bbva.elara.utility.interbackend.cics.exceptions.BusinessException")
                || name.equals("com.bbva.titan.client.model.TitanException")
                || name.equals("java.lang.NumberFormatException")
                || name.equals("org.springframework.web.client.RestClientException")
                || name.equals("org.springframework.web.client.HttpStatusCodeException")) {
            return true;
        }
        // Application exceptions: defined by the application itself (com.bbva.<uuaa>, not the architecture).
        return name.startsWith("com.bbva.") && !name.startsWith("com.bbva.elara.")
                && !name.startsWith("com.bbva.apx.");
    }

    // ------------------------------------------------------------------ library interface

    /** General, pags. 38-39; Patrones y antipatrones, pags. 6 and 24. */
    @Test
    public void libraryInterfaceMethodsFollowTheApxContract() {
        assumeTrue(component.type() == Component.Type.LIBRARY);
        List<String> violations = new ArrayList<>();
        for (JavaClass c : classes) {
            if (!c.isInterface()) {
                violations.add(c.getName() + " is not an interface: the library project only contains its interface "
                        + "(General, pag. 38)");
                continue;
            }
            for (JavaMethod m : c.getMethods()) {
                if (!m.getName().startsWith("execute")) {
                    violations.add(m.getFullName() + ": the name must start with \"execute\" (General, pags. 38-39)");
                }
                if (m.getName().length() > 48) {
                    violations.add(m.getFullName() + ": the name has " + m.getName().length() + " characters; "
                            + "maximum 48 (General, pag. 39)");
                }
                if (!m.getThrowsClause().isEmpty()) {
                    violations.add(m.getFullName() + ": declares throws; a library reports errors with addAdvice, "
                            + "not with exceptions (Patrones y antipatrones, pag. 6)");
                }
                if (!m.getRawReturnType().getName().equals("void") && !isAllowedType(m.getReturnType(), false)) {
                    violations.add(m.getFullName() + ": returns " + m.getReturnType().getName() + "; it must return "
                            + "DTOs, lists of DTOs or simple types, never JSONObject or Map (Patrones y antipatrones, "
                            + "pag. 24)");
                }
                for (JavaType parameter : m.getParameterTypes()) {
                    if (!isAllowedType(parameter, true)) {
                        violations.add(m.getFullName() + ": parameter of type " + parameter.getName() + "; use DTOs "
                                + "or simple types (Patrones y antipatrones, pag. 24)");
                    }
                }
            }
        }
        assertNoViolations("Library interface " + component.name(), violations);
    }

    private static final Set<String> SIMPLE_TYPES = Set.of("boolean", "int", "long", "double",
            "java.lang.String", "java.lang.Boolean", "java.lang.Integer", "java.lang.Long", "java.lang.Double",
            "java.math.BigDecimal", "java.math.BigInteger", "java.lang.Object");

    /** DTOs, simple types, java.time, List/Set/Collection of those; Map only as parameter (filters). */
    static boolean isAllowedType(JavaType type, boolean parameter) {
        if (type instanceof JavaParameterizedType) {
            JavaParameterizedType generic = (JavaParameterizedType) type;
            String raw = generic.toErasure().getName();
            boolean container = raw.equals("java.util.List") || raw.equals("java.util.Set")
                    || raw.equals("java.util.Collection") || (parameter && raw.equals("java.util.Map"));
            return container && generic.getActualTypeArguments().stream().allMatch(t -> isAllowedType(t, parameter));
        }
        JavaClass erased = type.toErasure();
        String name = erased.getName();
        if (SIMPLE_TYPES.contains(name) || name.startsWith("java.time.")) {
            return !"java.lang.Object".equals(name) || parameter;
        }
        if (name.equals("java.util.List") || name.equals("java.util.Set") || name.equals("java.util.Collection")
                || (parameter && name.equals("java.util.Map"))) {
            return true;
        }
        return name.matches("com\\.bbva\\.[a-z0-9]{4}\\.dto\\..+");
    }

    // ------------------------------------------------------------------ transaction

    /** Patrones y antipatrones, pag. 12: data access only in libraries. General, pag. 88. */
    @Test
    public void transactionsOnlyUseLibrariesDtosAndTheArchitecture() {
        assumeTrue(component.type() == Component.Type.TRANSACTION);
        List<String> violations = new ArrayList<>();
        for (JavaClass c : classes) {
            for (Dependency d : c.getDirectDependenciesFromSelf()) {
                JavaClass target = d.getTargetClass();
                if (!isAllowedFromTransaction(target)) {
                    violations.add(d.getDescription());
                }
            }
        }
        assertNoViolations("A transaction only calls libraries (getServiceLibrary) and uses DTOs and the "
                + "architecture; data access (JdbcUtils, java.sql, files...) belongs to the libraries "
                + "(Patrones y antipatrones, pag. 12)", violations);
    }

    static boolean isAllowedFromTransaction(JavaClass target) {
        String pkg = target.getPackageName();
        if (target.isPrimitive() || target.isArray() && isAllowedFromTransaction(target.getBaseComponentType())) {
            return true;
        }
        return pkg.equals("java.lang") || pkg.equals("java.util") || pkg.equals("java.math")
                || pkg.startsWith("java.time") || pkg.equals("java.lang.invoke") || pkg.equals("org.slf4j")
                || pkg.equals("com.bbva.elara.transaction") || pkg.startsWith("com.bbva.elara.domain.")
                || pkg.equals("com.bbva.elara.domain") || pkg.startsWith("com.bbva.apx.exception.")
                || pkg.equals(component.rootPackage())
                || pkg.matches("com\\.bbva\\.[a-z0-9]{4}\\.dto\\..+")
                || pkg.matches("com\\.bbva\\.[a-z0-9]{4}\\.lib\\.r[0-9a-z]{3}");
    }

    /** General, pag. 88: the transaction class only implements execute(). */
    @Test
    public void transactionClassOnlyImplementsExecute() {
        assumeTrue(component.type() == Component.Type.TRANSACTION);
        List<String> violations = new ArrayList<>();
        for (JavaClass c : classes) {
            if (c.getModifiers().contains(JavaModifier.ABSTRACT) || !c.getSimpleName().endsWith("Transaction")) {
                continue;
            }
            for (JavaMethod m : c.getMethods()) {
                boolean exposed = m.getModifiers().contains(JavaModifier.PUBLIC)
                        || m.getModifiers().contains(JavaModifier.PROTECTED);
                if (exposed && !m.getName().equals("execute") && !m.getModifiers().contains(JavaModifier.SYNTHETIC)) {
                    violations.add(m.getFullName() + " is " + (m.getModifiers().contains(JavaModifier.PUBLIC)
                            ? "public" : "protected") + "; helpers must be private");
                }
            }
        }
        assertNoViolations("The transaction class only implements execute(); the parameters are in the generated "
                + "abstract class (General, pag. 88)", violations);
    }

    // ------------------------------------------------------------------ helpers

    private static void collect(EvaluationResult result, List<String> violations) {
        violations.addAll(result.getFailureReport().getDetails());
    }

    private static void assertNoViolations(String rule, List<String> violations) {
        StringBuilder message = new StringBuilder("\n\nREGLA APX INCUMPLIDA en ").append(component.name())
                .append(":\n  ").append(rule).append("\n");
        violations.forEach(v -> message.append("  - ").append(v).append('\n'));
        assertTrue(message.toString(), violations.isEmpty());
    }
}
