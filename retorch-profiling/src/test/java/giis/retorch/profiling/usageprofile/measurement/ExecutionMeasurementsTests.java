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
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static giis.retorch.profiling.Base.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.fail;

public class ExecutionMeasurementsTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void testTimelineJoinsPhasesAndResources() throws IOException {
        Timeline t = timeline();
        assertEquals(81, t.slices.size());
        assertEquals(Phase.COI_SETUP, t.slices.get(0).coiPhase);
        assertEquals(null, t.slices.get(30).coiPhase);
        assertEquals(Phase.COI_TEARDOWN, t.slices.get(75).coiPhase);
        assertEquals(1.5, t.peakCpu(), 1e-9);
        assertEquals(1.5, t.peakMemGb(), 1e-9);
        assertEquals(1.0, t.peakDiskGb(), 1e-9);
        // at second 25 both TJobs run their test execution
        assertEquals(2, t.slices.get(25).loads.size());
        assertEquals(Phase.TJOB_TESTEXEC, t.slices.get(25).loads.get(0).phase);
    }

    @Test
    public void testRealJenkinsRunIsReadFromASingleFile() throws IOException {
        Timeline t = ExecutionMeasurements.read(Paths.get(TEST_PATH_INPUT + "real-run.csv")).toTimeline();
        // 10 TJobs measured by the pipeline; the execution lasts from the COI set-up to the COI tear-down (316 s)
        assertEquals(317, t.slices.size());
        assertTrue(t.peakCpu() > 1.0);
        assertTrue(t.peakMemGb() > 0.1);
        java.util.Set<String> tjobs = new java.util.HashSet<>();
        for (Slice s : t.slices) {
            for (Load l : s.loads) tjobs.add(l.tjob);
        }
        assertEquals(10, tjobs.size());
    }

    @Test(expected = IOException.class)
    public void testIncompletePhasesAreRejected() throws IOException {
        Path file = tmp.newFile("incomplete.csv").toPath();
        Files.write(file, ("kind;tjobname;stage;item;start;end;cpu_percent;mem_bytes;disk_bytes\n"
                + "phase;tjoba;0;tjob-setup;1700000010;1700000020;;;\n").getBytes(StandardCharsets.UTF_8));
        ExecutionMeasurements.read(file);
    }

    @Test
    public void testUnknownRowKindIsRejected() throws IOException {
        Path file = tmp.newFile("unknown-kind.csv").toPath();
        Files.write(file, ("kind;tjobname;stage;item;start;end;cpu_percent;mem_bytes;disk_bytes\n"
                + "phase;tjoba;0;tjob-setup;1700000010;1700000020;;;\n"
                + "sampel;tjoba;0;web-1;1700000015;;50;1024;1024\n").getBytes(StandardCharsets.UTF_8));
        try {
            ExecutionMeasurements.read(file);
            org.junit.Assert.fail("An unknown row kind must be rejected");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("Unknown row kind 'sampel'"));
        }
    }

    @Test
    public void testUnclosedCsvQuoteNamesTheSource() throws IOException {
        Path file = tmp.newFile("unclosed.csv").toPath();
        String csv = String.join(";", UsageCsvReader.COLUMNS) + "\nsample;tjoba;0;\"web\n";
        Files.write(file, csv.getBytes(StandardCharsets.UTF_8));
        IOException error = assertThrows(IOException.class, () -> ExecutionMeasurements.read(file));
        assertTrue(error.getMessage(), error.getMessage().contains(file.toString()));
    }

    @Test
    public void testMalformedUsageIdentifiesSourceRecordAndColumn() throws IOException {
        assertInvalidRow("phase;tjoba;0;tjob-setup;no-time;20;;;", "start");
        assertInvalidRow("phase;tjoba;0;tjob-setup;10;;;;", "end");
        assertInvalidRow("sample;tjoba;0;web;15;;NaN;1024;1024", "cpu_percent");
        assertInvalidRow("sample;tjoba;0;web;15;;50;1024", "disk_bytes");
        assertInvalidRow("sample;tjoba;0;;15;;50;1024;1024", "item");
        assertInvalidRow("container;tjoba;0;web;15;;;;;app;Infinity;", "image_bytes");
    }

    private void assertInvalidRow(String row, String column) throws IOException {
        Path file = tmp.newFile().toPath();
        Files.write(file, (String.join(";", UsageCsvReader.COLUMNS) + "\n" + row + "\n")
                .getBytes(StandardCharsets.UTF_8));
        try {
            ExecutionMeasurements.read(file);
            fail("Expected an IOException for " + row);
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(file.toString()));
            assertTrue(e.getMessage(), e.getMessage().contains("record 1"));
            assertTrue(e.getMessage(), e.getMessage().contains("column '" + column + "'"));
        }
    }

    @Test
    public void testTJobMetricsComeFromPhasesAndTimeline() throws IOException {
        ExecutionMeasurements m = ExecutionMeasurements.read(Paths.get(TEST_PATH_INPUT + "usage.csv"));
        Map<String, TJobMetrics> metrics = m.tjobMetrics(m.toTimeline());
        assertEquals(2, metrics.size());
        TJobMetrics a =metrics.get("tjoba");
        assertEquals(10.0, a.startSec, 1e-9);
        assertEquals(10.0, metrics.get("tjobb").startSec, 1e-9);
        assertEquals(10.0, a.setupSec, 1e-9);
        assertEquals(40.0, a.execSec, 1e-9);
        assertEquals(10.0, a.teardownSec, 1e-9);
        assertEquals(1.0, a.peakCpu, 1e-9);
        assertEquals(1.0, a.peakMemGb, 1e-9);
        assertEquals(20.0, metrics.get("tjobb").execSec, 1e-9);
        assertEquals(0.5, metrics.get("tjobb").peakCpu, 1e-9);
        assertEquals(0.5, metrics.get("tjobb").peakMemGb, 1e-9);
    }

    @Test
    public void testPeakDiskIncludesImagesAndVolumesAndSharedImagesCountOncePerTJob() throws IOException {
        Timeline t = containers().toTimeline();
        // second 12: tjoba = web layer 0.25 + app:1 image 1; tjobb = redis:7 image 2
        assertEquals(3.25, t.slices.get(12).loads.get(0).diskGb + t.slices.get(12).loads.get(1).diskGb, 1e-9);
        // second 22: db-1 appears (shares app:1, adds a 0.5 GB volume); web layer 0.5 -> tjoba = 0.5 + 0.5 + 1; tjobb = 2
        assertEquals(4.0, t.peakDiskGb(), 1e-9);
        assertEquals(4.0, t.peakCpu(), 1e-9); // second 32: tjoba 2 + 1.5, tjobb 0.5 (not affected by storage)
        assertEquals(1.0, ExecutionMeasurements.read(Paths.get(TEST_PATH_INPUT + "usage.csv")).toTimeline().peakDiskGb(), 1e-9);
    }

    @Test
    public void testContainerUsageHasPeaksAveragesAndStorage() throws IOException {
        Map<String, List<ContainerUsageDTO>> usage = containers().containerUsage();
        assertEquals(set("tjoba", "tjobb"), usage.keySet());
        List<ContainerUsageDTO> a = usage.get("tjoba");
        assertEquals(2, a.size());
        ContainerUsageDTO db = a.get(0);
        assertEquals("db-1", db.name);
        assertEquals("app:1", db.image);
        assertEquals(1.5, db.peakCpu, 1e-9);
        assertEquals(1.0, db.avgCpu, 1e-9);
        assertEquals(0.5, db.peakMemGb, 1e-9);
        assertEquals(0.5, db.avgMemGb, 1e-9);
        assertEquals(0.0, db.layerGb, 1e-9);
        assertEquals(1.0, db.imageGb, 1e-9);
        assertEquals(0.5, db.volumeGb, 1e-9);
        assertEquals(1.5, db.storageGb, 1e-9);
        ContainerUsageDTO web = a.get(1);
        assertEquals("web-1", web.name);
        assertEquals(2.0, web.peakCpu, 1e-9);
        assertEquals(1.5, web.avgCpu, 1e-9);
        assertEquals(2.0, web.peakMemGb, 1e-9);
        assertEquals(1.5, web.avgMemGb, 1e-9);
        assertEquals(0.5, web.layerGb, 1e-9);
        assertEquals(1.0, web.imageGb, 1e-9); // a shared image counts fully in each container row
        assertEquals(1.5, web.storageGb, 1e-9);
        assertEquals("redis:7", usage.get("tjobb").get(0).image);
        assertEquals(2.0, usage.get("tjobb").get(0).imageGb, 1e-9);
    }

    /**
     * The shape {@code resourcemonitor.sh export} gives the containerized browsers: rows of the Grid containers assigned to
     * the TJobs (here split between two parallel TJobs), with a container row per TJob. The reader needs no change.
     */
    @Test
    public void testBrowserContainersAreContainersOfTheTJobsThatUsedThem() throws IOException {
        ExecutionMeasurements m = ExecutionMeasurements.read(Paths.get(TEST_PATH_INPUT + "usage-browsers.csv"));
        Map<String, List<ContainerUsageDTO>> usage = m.containerUsage();
        assertEquals(set("selenium-node-chrome-1", "selenium-video-1", "web-1"), names(usage.get("tjoba")));
        assertEquals(set("selenium-node-chrome-1"), names(usage.get("tjobb")));
        for (ContainerUsageDTO c : usage.get("tjoba")) {
            if ("selenium-node-chrome-1".equals(c.name)) {
                assertEquals("selenium/node-chrome:4", c.image);
                assertEquals(0.5, c.peakCpu, 1e-9);
                assertEquals(1.0, c.imageGb, 1e-9); // every TJob keeps the full image of the shared container
                assertEquals(0.09765625, c.layerGb, 1e-9);
            }
        }
        // global peak disk: layers 0.25 + 2 x 0.09765625, plus the distinct images once: app 1 + node-chrome 1 + video 0.5
        assertEquals(2.9453125, m.toTimeline().peakDiskGb(), 1e-9);
    }

    private static java.util.Set<String> names(List<ContainerUsageDTO> list) {
        java.util.Set<String> names = new java.util.TreeSet<>();
        for (ContainerUsageDTO c : list) {
            names.add(c.name);
        }
        return names;
    }
}
