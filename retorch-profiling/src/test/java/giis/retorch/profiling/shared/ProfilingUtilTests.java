/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.shared;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** The helpers of the {@code shared} package. */
public class ProfilingUtilTests {

    @Test
    public void testBlankTextHelpers() {
        assertTrue(ProfilingUtil.isBlank(null));
        assertTrue(ProfilingUtil.isBlank("  \t"));
        assertFalse(ProfilingUtil.isBlank(" a "));
        assertNull(ProfilingUtil.trimToNull(" "));
        assertEquals("a", ProfilingUtil.trimToNull(" a "));
        assertEquals("b", ProfilingUtil.firstNonBlank(null, " ", " b ", "c"));
        assertEquals("", ProfilingUtil.firstNonBlank(null, " "));
    }

    @Test
    public void testLowerCaseDoesNotDependOnTheLocale() {
        assertEquals("title", ProfilingUtil.lower("TITLE"));
    }

    @Test
    public void testImmutableCopyIsACopyThatCannotBeModifiedAndNullIsEmpty() {
        List<String> source = new ArrayList<>(Arrays.asList("a", "b"));
        List<String> copy = ProfilingUtil.immutableCopy(source);
        source.add("c");
        assertEquals(Arrays.asList("a", "b"), copy);
        try {
            copy.add("d");
            fail("the copy must not be modifiable");
        } catch (UnsupportedOperationException expected) {
            assertEquals(2, copy.size());
        }
        assertTrue(ProfilingUtil.immutableCopy(null).isEmpty());
    }

    @Test
    public void testRoundingAndFormatting() {
        assertEquals(1.235, ProfilingUtil.round(1.23456, 3), 1e-12);
        assertEquals("2", ProfilingUtil.fmt(2.0));
        assertEquals("1.46", ProfilingUtil.fmt(1.456));
        assertEquals("0.5", ProfilingUtil.fmt(0.5));
    }

    @Test
    public void testCommaSeparatedValuesAreTrimmedAndBlanksIgnored() {
        assertEquals(Arrays.asList("westeurope", "northeurope"), ProfilingUtil.splitCsv("westeurope, northeurope"));
        assertEquals(Arrays.asList("a"), ProfilingUtil.splitCsv(" a ,, "));
        assertEquals(Collections.emptyList(), ProfilingUtil.splitCsv(null));
        assertEquals(Collections.emptyList(), ProfilingUtil.splitCsv(" "));
    }

    @Test
    public void testWorkspaceIsTheVariableOrTheCurrentFolder() {
        Map<String, String> env = new HashMap<>();
        assertEquals(Paths.get("."), ProfilingUtil.workspace(env));
        env.put("WORKSPACE", "");
        assertEquals(Paths.get("."), ProfilingUtil.workspace(env));
        env.put("WORKSPACE", "/ws");
        assertEquals(Paths.get("/ws"), ProfilingUtil.workspace(env));
    }

    @Test
    public void testResourceIsReadAndAMissingOneFailsWithTheModuleException() {
        assertTrue(ResourceUtil.read("usageprofile/usageprofile.html").contains("<html"));
        try {
            ResourceUtil.read("usageprofile/nothing.txt");
            fail("a missing resource must be reported");
        } catch (ProfilingException expected) {
            assertTrue(expected.getMessage().contains("usageprofile/nothing.txt"));
        }
    }

    @Test
    public void testTheExceptionAddsTheCauseToTheMessage() {
        ProfilingException e = new ProfilingException("cannot read", new IllegalStateException("boom"));
        assertTrue(e.getMessage().startsWith("cannot read. Caused by:"));
        assertTrue(e.getMessage().contains("boom"));
        assertEquals("plain", new ProfilingException("plain").getMessage());
    }
}
