/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static giis.retorch.profiling.Base.*;

public class UsageContractFixtureTests {

    @Test
    public void testUsageFixtureHasExactlyTheColumnsTheReaderExpects() throws Exception {
        List<String> lines = Files.readAllLines(fixture("usage.csv"), StandardCharsets.UTF_8);
        assertEquals(UsageCsvReader.COLUMNS, Arrays.asList(lines.get(0).split(";", -1)));
        Set<String> kinds = new HashSet<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] cells = line.split(";", -1);
            assertEquals("every row has all the columns: " + line, UsageCsvReader.COLUMNS.size(), cells.length);
            kinds.add(cells[0]);
        }
        assertEquals(set("phase", "sample", "container"), kinds);
    }
}
