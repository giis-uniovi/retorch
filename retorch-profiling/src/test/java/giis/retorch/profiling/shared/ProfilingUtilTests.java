/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.shared;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/** The helpers of the {@code shared} package. */
public class ProfilingUtilTests {

    @Test
    public void testTextHelpers() {
        assertTrue(ProfilingUtil.isBlank(null));
        assertTrue(ProfilingUtil.isBlank("  \t"));
        assertFalse(ProfilingUtil.isBlank(" a "));
        assertNull(ProfilingUtil.trimToNull(" "));
        assertEquals("a", ProfilingUtil.trimToNull(" a "));
        assertEquals("b", ProfilingUtil.firstNonBlank(null, " ", " b ", "c"));
        assertEquals("", ProfilingUtil.firstNonBlank(null, " "));
        assertEquals("title", ProfilingUtil.lower("TITLE"));
        assertEquals(Arrays.asList("westeurope", "northeurope"), ProfilingUtil.splitCsv(" westeurope, northeurope ,, "));
        assertEquals(Collections.emptyList(), ProfilingUtil.splitCsv(null));
        assertEquals(Paths.get("."), ProfilingUtil.workspace(Collections.emptyMap()));
        assertEquals(Paths.get("."), ProfilingUtil.workspace(Collections.singletonMap("WORKSPACE", "")));
        assertEquals(Paths.get("/ws"), ProfilingUtil.workspace(Collections.singletonMap("WORKSPACE", "/ws")));
    }

    @Test
    public void testNumbersAreRoundedFormattedAndParsed() {
        assertEquals(1.235, ProfilingUtil.round(1.23456, 3), 1e-12);
        assertEquals("2", ProfilingUtil.fmt(2.0));
        assertEquals("1.46", ProfilingUtil.fmt(1.456));
        assertEquals(8, ProfilingUtil.parseNumber("8 GiB", -1), 0);
        assertEquals(1024.5, ProfilingUtil.parseNumber("1,024.5 GiB", -1), 0);
        for (String invalid : new String[]{"NA", "", null}) {
            assertEquals(invalid, -1, ProfilingUtil.parseNumber(invalid, -1), 0);
        }
    }

    @Test
    public void testImmutableCopyIsACopyThatCannotBeModifiedAndNullIsEmpty() {
        List<String> source = new ArrayList<>(Arrays.asList("a", "b"));
        List<String> copy = ProfilingUtil.immutableCopy(source);
        source.add("c");
        assertEquals(Arrays.asList("a", "b"), copy);
        assertThrows(UnsupportedOperationException.class, () -> copy.add("d"));
        assertTrue(ProfilingUtil.immutableCopy(null).isEmpty());
    }

    @Test
    public void testAMissingResourceFailsWithTheModuleException() {
        assertTrue(ResourceUtil.read("usageprofile/usageprofile.html").contains("<html"));
        ProfilingException e = assertThrows(ProfilingException.class, () -> ResourceUtil.read("usageprofile/nothing.txt"));
        assertEquals("Resource not found on the classpath: usageprofile/nothing.txt", e.getMessage());
        assertEquals("cannot read. Caused by: java.lang.IllegalStateException: boom",
                new ProfilingException("cannot read", new IllegalStateException("boom")).getMessage());
        assertEquals("cannot read", new ProfilingException("cannot read", null).getMessage());
    }
}
