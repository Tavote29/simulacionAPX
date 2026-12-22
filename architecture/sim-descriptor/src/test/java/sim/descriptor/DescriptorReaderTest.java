package sim.descriptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class DescriptorReaderTest {

    private static TransactionDescriptor sample() throws Exception {
        try (InputStream in = DescriptorReaderTest.class.getResourceAsStream("/SIMUT999-01-MX.xml")) {
            return DescriptorReader.read(in, "SIMUT999-01-MX.xml");
        }
    }

    private static TransactionDescriptor read(String xml, String fileName) throws Exception {
        return DescriptorReader.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), fileName);
    }

    @Test
    void readsHeaderAndOrdersParameters() throws Exception {
        TransactionDescriptor d = sample();
        assertEquals("SIMUT999-01-MX", d.key());
        assertEquals("com.bbva.simu", d.javaPackage());
        assertEquals("SIMUT99901MXTransaction", d.transactionClassName());
        assertEquals("AbstractSIMUT99901MXTransaction", d.abstractClassName());
        assertEquals("customerIn", d.paramsIn().get(0).name());
        assertTrue(d.paramsIn().get(0).mandatory());
        assertEquals(10, d.paramsIn().get(0).length());
        assertEquals(ParameterKind.DTO, d.paramsIn().get(2).kind());
        assertEquals(ParameterKind.LIST, d.paramsOut().get(0).kind());
        assertEquals("Test transaction", d.description());
    }

    @Test
    void accessorsFollowTheApxCliNaming() throws Exception {
        TransactionDescriptor d = sample();
        assertEquals("Customerin", d.paramsIn().get(0).accessorSuffix());
        assertEquals("List<AccountDTO>", d.paramsOut().get(0).javaType());
    }

    @Test
    void generatesTheAbstractClass() throws Exception {
        String source = AbstractClassGenerator.generate(sample());
        assertTrue(source.contains("package com.bbva.simu;"));
        assertTrue(source.contains("import com.bbva.simu.dto.accounts.AccountDTO;"));
        assertTrue(source.contains("import java.util.List;"));
        assertTrue(source.contains("public abstract class AbstractSIMUT99901MXTransaction extends AbstractTransaction"));
        assertTrue(source.contains("protected String getCustomerin() {\n        return (String) this.getParameter(\"customerIn\");"));
        assertTrue(source.contains("protected Long getLimit()"));
        assertTrue(source.contains("protected void setCustomerlist(final List<AccountDTO> field) {\n"
                + "        this.addParameter(\"customerList\", field);"));
        assertTrue(source.contains("protected void setTotal(final Double field)"));
        assertFalse(source.contains("TODO"));
    }

    @Test
    void rejectsAFileNameThatDoesNotMatch() {
        DescriptorException e = assertThrows(DescriptorException.class, () -> read(
                "<transaction transactionName='SIMUT001' application='SIMU' version='01' country='MX'/>",
                "SIMUT002-01-MX.xml"));
        assertTrue(e.getMessage().contains("SIMUT001-01-MX.xml"));
    }

    @Test
    void rejectsUnsupportedTypesAndBadNames() {
        assertThrows(DescriptorException.class, () -> read("<transaction transactionName='SIMUT001' application='SIMU'"
                + " version='01' country='MX'><paramsIn><parameter name='a' type='Date'/></paramsIn></transaction>",
                "SIMUT001-01-MX.xml"));
        assertThrows(DescriptorException.class, () -> read("<transaction transactionName='SIMUT001' application='SIMU'"
                + " version='01' country='MX'><paramsIn><parameter name='a-b' type='String'/></paramsIn></transaction>",
                "SIMUT001-01-MX.xml"));
        assertThrows(DescriptorException.class, () -> read("<transaction transactionName='XXXXT001' application='SIMU'"
                + " version='01' country='MX'/>", "XXXXT001-01-MX.xml"));
        assertThrows(DescriptorException.class, () -> read("<transaction transactionName='SIMUT001' application='SIMU'"
                + " version='01' country='MX'><paramsOut><dto name='a' package='AccountDTO'/></paramsOut></transaction>",
                "SIMUT001-01-MX.xml"));
        assertThrows(DescriptorException.class, () -> read("not xml", "SIMUT001-01-MX.xml"));
    }

    @Test
    void rejectsParametersThatWouldGenerateTheSameAccessor() {
        DescriptorException e = assertThrows(DescriptorException.class, () -> read("<transaction transactionName="
                + "'SIMUT001' application='SIMU' version='01' country='MX'><paramsIn><parameter name='accountId' "
                + "type='String'/><parameter name='accountID' type='String'/></paramsIn></transaction>",
                "SIMUT001-01-MX.xml"));
        assertTrue(e.getMessage().contains("duplicated"));
    }

    @Test
    void fileNamePatternMatchesApxNaming() {
        assertTrue(DescriptorReader.FILE_NAME.matcher("SIMUT001-01-MX.xml").matches());
        assertFalse(DescriptorReader.FILE_NAME.matcher("SIMUR001-app.xml").matches());
    }
}
