/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import giis.retorch.profiling.usageprofile.dto.measurement.ContainerUsageDTO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static giis.retorch.profiling.Base.containers;
import static giis.retorch.profiling.Base.measurements;
import static giis.retorch.profiling.Base.set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ExecutionMeasurementsTests {

    private static final double EPS = 1e-9;
    private static final long GIB = 1073741824L;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** A usage file with these rows after the header. */
    private Path usage(String... rows) throws IOException {
        Path file = tmp.newFile().toPath();
        String csv = String.join(";", UsageCsvReader.COLUMNS) + "\n" + String.join("\n", rows) + "\n";
        Files.write(file, csv.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    /** Phases of a TJob: set-up, test execution and tear-down of 10 s each, from {@code start}. */
    static String phases(String tjob, long start) {
        return "phase;" + tjob + ";0;tjob-setup;" + start + ";" + (start + 10) + ";;;;;;\n"
                + "phase;" + tjob + ";0;tjob-testexec;" + (start + 10) + ";" + (start + 20) + ";;;;;;\n"
                + "phase;" + tjob + ";0;tjob-teardown;" + (start + 20) + ";" + (start + 30) + ";;;;;;";
    }

    @Test
    public void testTimelineAndMetricsJoinPhasesAndResources() throws IOException {
        ExecutionMeasurements m = measurements();
        Timeline t = m.toTimeline();
        assertEquals(81, t.slices.size());
        assertEquals(Phase.COI_SETUP, t.slices.get(0).coiPhase);
        assertNull(t.slices.get(30).coiPhase);
        assertEquals(Phase.COI_TEARDOWN, t.slices.get(75).coiPhase);
        assertEquals(1.5, t.peakCpu(), EPS);
        assertEquals(1.5, t.peakMemGb(), EPS);
        assertEquals(1.0, t.peakDiskGb(), EPS);
        assertEquals("at second 25 both TJobs run their tests", 2, t.slices.get(25).loads.size());
        assertEquals(Phase.TJOB_TESTEXEC, t.slices.get(25).loads.get(0).phase);

        Map<String, TJobMetrics> metrics = m.tjobMetrics(t);
        assertEquals(set("tjoba", "tjobb"), metrics.keySet());
        TJobMetrics a = metrics.get("tjoba");
        assertEquals(10.0, a.startSec, EPS);
        assertEquals(10.0, a.setupSec, EPS);
        assertEquals(40.0, a.execSec, EPS);
        assertEquals(10.0, a.teardownSec, EPS);
        assertEquals(1.0, a.peakCpu, EPS);
        assertEquals(1.0, a.peakMemGb, EPS);
        assertEquals("a file without container rows", Collections.emptyMap(), m.containerUsage());

        // the times of usage.csv are milliseconds; up to 1e11 they are seconds
        Timeline seconds = ExecutionMeasurements.read(usage(phases("tjoba", 100_000_000_000L - 30),
                "phase;COI;;COI-setup;99999999970;99999999980;;;")).toTimeline();
        assertEquals(31, seconds.slices.size());
        assertNull("a COI without tear-down is ignored", seconds.slices.get(0).coiPhase);
    }

    @Test
    public void testContainersHavePeaksAveragesAndStorage() throws IOException {
        ExecutionMeasurements m = containers();
        List<ContainerUsageDTO> usage = m.containerUsage().get("tjoba");
        assertEquals(2, usage.size());
        ContainerUsageDTO web = usage.get(1);
        assertEquals("web-1", web.name);
        assertEquals("app:1", web.image);
        assertEquals(2.0, web.peakCpu, EPS);
        assertEquals(1.5, web.avgCpu, EPS);
        assertEquals(2.0, web.peakMemGb, EPS);
        assertEquals(1.5, web.avgMemGb, EPS);
        assertEquals(0.5, web.layerGb, EPS);
        assertEquals("a shared image counts fully in each container", 1.0, web.imageGb, EPS);
        assertEquals(1.5, web.storageGb, EPS);

        Timeline t = m.toTimeline();
        // second 12: tjoba = layer of web 0.25 + image app:1 1; second 22: db-1 shares app:1 and adds a volume of 0.5 GB
        assertEquals(1.25, t.slices.get(12).loads.get(0).diskGb, EPS);
        assertEquals(2.0, t.slices.get(22).loads.get(0).diskGb, EPS);
        assertEquals("with the image redis:7 of tjobb", 4.0, t.peakDiskGb(), EPS);
    }

    /** Rows in any order and the values that a row can leave empty. */
    @Test
    public void testRowsAreReadInAnyOrderAndTheirOptionalValuesCanBeMissing() throws IOException {
        ExecutionMeasurements m = ExecutionMeasurements.read(usage(phases("tjoba", 1000), phases("tjobwithoutrows", 1000),
                phases("tjobwithoutsamples", 1000),
                // the first container row counts, in the file they can be in any order
                "container;tjoba;;web;1015;;;;;later:1;" + 4 * GIB + ";0",
                "container;tjoba;;web;1005;;;;;first:1;" + GIB + ";0",
                "container;tjoba;;web;1005;;;;;repeated:1;" + 4 * GIB + ";0",
                "sample;tjoba;;web;1012;;200;0;0;;;",
                "sample;tjoba;;web;1008;;100;0;0;;;",
                "container;tjoba;;without-samples;1010;;;;;idle:1;" + GIB + ";0",
                "container;tjobwithoutsamples;;only-its-name;;;;;;;;",
                "sample;tjoba;;without-container-row;1002;;0;0;0;;;",
                // the first sample can be older than the container row
                "container;tjoba;;early;1006;;;;;early:1;" + GIB + ";0",
                "sample;tjoba;;early;1002;;0;0;0;;;",
                // the COI can be shorter than the TJobs
                "phase;COI;;COI-setup;1003;1005;;;;;;", "phase;COI;;coi-teardown;1006;1008;;;;;;"));
        Timeline t = m.toTimeline();
        assertEquals(31, t.slices.size());
        assertEquals("only the TJobs with measurements", 2, t.slices.get(15).loads.size());
        double[][] expected = {{1, 0, 0}, {2, 1, 0}, {5, 2, 0}, {8, 2, 1}, {10, 3, 1}, {12, 3, 2}, {15, 3, 2}}; // second, disk, vCPU
        for (double[] e : expected) {
            Load load = t.slices.get((int) e[0]).loads.get(0);
            assertEquals("disk at " + e[0], e[1], load.diskGb, EPS);
            assertEquals("vCPU at " + e[0], e[2], load.cpu, EPS);
        }
        Phase[] coi = {null, null, null, Phase.COI_SETUP, Phase.COI_SETUP, null, Phase.COI_TEARDOWN};
        for (int i = 0; i < coi.length; i++) {
            assertEquals("COI at " + i, coi[i], t.slices.get(i).coiPhase);
        }
        assertNull(t.slices.get(20).coiPhase);

        assertNull("without measurements", m.tjobMetrics(t).get("tjobwithoutrows").peakCpu);
        assertEquals(set("tjoba"), m.containerUsage().keySet());
        List<ContainerUsageDTO> usage = m.containerUsage().get("tjoba");
        assertEquals(Arrays.asList("early early:1 0.0", "web first:1 2.0", "without-container-row  0.0", "without-samples idle:1 0.0"),
                usage.stream().map(c -> c.name + " " + c.image + " " + c.peakCpu).collect(Collectors.toList()));
    }

    @Test
    public void testInvalidFilesAreRejectedWithTheFileAndTheProblem() throws IOException {
        String[][] cases = {
            {"No TJob lifecycle phases found in %s", "phase;COI;;COI-setup;10;20;;;"},
            {"Incomplete lifecycle phases for tjoba in %s", "phase;tjoba;0;tjob-setup;10;20;;;"},
            {"Incomplete lifecycle phases for tjoba in %s", "phase;tjoba;0;tjob-setup;10;20;;;\nphase;tjoba;0;tjob-testexec;20;30;;;"},
            {"Incomplete lifecycle phases for tjoba in %s", "phase;tjoba;0;tjob-teardown;10;20;;;"},
            {"Unknown row kind 'sampel' in %s, record 1, column 'kind'", "sampel;tjoba;0;web;15;;50;1024;1024"},
            {"Invalid number 'no-time' in %s, record 1, column 'start'", "phase;tjoba;0;tjob-setup;no-time;20;;;"},
            {"Missing required value in %s, record 1, column 'end'", "phase;tjoba;0;tjob-setup;10;;;;"},
            {"Invalid number 'NaN' in %s, record 1, column 'cpu_percent'", "sample;tjoba;0;web;15;;NaN;1024;1024"},
            {"Missing required value in %s, record 1, column 'disk_bytes'", "sample;tjoba;0;web;15;;50;1024"},
            {"Missing required value in %s, record 1, column 'item'", "sample;tjoba;0;;15;;50;1024;1024"},
            {"Invalid number 'Infinity' in %s, record 1, column 'image_bytes'", "container;tjoba;0;web;15;;;;;app;Infinity;"},
            {"Cannot parse %s: ", "sample;tjoba;0;\"unclosed"}};
        for (String[] c : cases) {
            Path file = usage(c[1]);
            IOException e = assertThrows(c[1], IOException.class, () -> ExecutionMeasurements.read(file));
            assertTrue(e.getMessage(), e.getMessage().startsWith(String.format(c[0], file)));
        }
    }
}
