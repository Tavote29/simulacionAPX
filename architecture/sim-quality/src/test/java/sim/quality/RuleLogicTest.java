package sim.quality;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Set;
import java.util.TreeSet;

import org.junit.Test;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.TryCatchBlock;
import com.tngtech.archunit.core.importer.ClassFileImporter;

import sim.quality.fixtures.Fixtures;

public class RuleLogicTest {

    private static final JavaClasses CLASSES = new ClassFileImporter().importPackages("sim.quality.fixtures");

    @Test
    public void onlyCatchableExceptionsPass() {
        Set<String> caught = new TreeSet<>();
        Set<String> rejected = new TreeSet<>();
        for (JavaCodeUnit unit : CLASSES.get(Fixtures.class).getCodeUnits()) {
            for (TryCatchBlock block : unit.getTryCatchBlocks()) {
                for (JavaClass type : block.getCaughtThrowables()) {
                    caught.add(type.getName());
                    if (!ApxQualityRulesTest.isCatchable(type)) {
                        rejected.add(type.getName());
                    }
                }
            }
        }
        assertEquals(Set.of("java.lang.Exception", "java.lang.NumberFormatException"), caught);
        assertEquals(Set.of("java.lang.Exception"), rejected);
    }

    @Test
    public void librarySignaturesAllowDtosAndSimpleTypesButNotMapsOrPlainClasses() {
        JavaClass signatures = CLASSES.get(Fixtures.Signatures.class);
        assertTrue(allowedReturn(signatures.getMethod("executeAllowedList")));
        assertFalse(allowedReturn(signatures.getMethod("executeForbiddenMap")));
        assertFalse(allowedReturn(signatures.getMethod("executeForbiddenPlain")));
        JavaMethod withMap = signatures.getMethod("executeAllowedMapParameter", java.util.Map.class);
        assertTrue(ApxQualityRulesTest.isAllowedType(withMap.getParameterTypes().get(0), true));
        assertFalse(ApxQualityRulesTest.isAllowedType(withMap.getParameterTypes().get(0), false));
    }

    private static boolean allowedReturn(JavaMethod method) {
        return ApxQualityRulesTest.isAllowedType(method.getReturnType(), false);
    }
}
