/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.measurement.TimelineSeriesDTO;
import giis.retorch.profiling.usageprofile.measurement.ExecutionMeasurements;
import giis.retorch.profiling.usageprofile.measurement.Load;
import giis.retorch.profiling.usageprofile.measurement.Slice;
import giis.retorch.profiling.usageprofile.measurement.Timeline;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class TimelineSamplerTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** A timeline of about {@code seconds} seconds with a changing, non-round load. */
    private Timeline timeline(int seconds) throws IOException {
        StringBuilder csv = new StringBuilder("kind;tjobname;stage;item;start;end;cpu_percent;mem_bytes;disk_bytes\n");
        csv.append("phase;COI;;COI-setup;1700000000;1700000010;;;\n");
        csv.append("phase;tjoba;0;tjob-setup;1700000010;1700000020;;;\n");
        csv.append("phase;tjoba;0;tjob-testexec;1700000020;").append(1700000000 + seconds).append(";;;\n");
        csv.append("phase;tjoba;0;tjob-teardown;").append(1700000000 + seconds).append(';').append(1700000010 + seconds).append(";;;\n");
        csv.append("phase;COI;;coi-teardown;").append(1700000010 + seconds).append(';').append(1700000020 + seconds).append(";;;\n");
        for (int s = 12; s < seconds; s += 3) {
            csv.append("sample;tjoba;;web-1;").append(1700000000 + s).append(';').append(";").append(33.3333 + s % 7)
                    .append(';').append(1073741824L + s * 1234567L).append(';').append(1073741824L + s * 7654321L).append('\n');
        }
        Path usage = tmp.newFile().toPath();
        Files.write(usage, csv.toString().getBytes(StandardCharsets.UTF_8));
        return ExecutionMeasurements.read(usage).toTimeline();
    }

    private static boolean hasAtMost3Decimals(double v) {
        return v == ProfilingUtil.round(v, 3);
    }

    @Test
    public void testAShortTimelineKeepsOnePointPerSecond() throws IOException {
        Timeline t = timeline(200);
        assertTrue(t.slices.size() <= TimelineSampler.MAX_POINTS);
        TimelineSeriesDTO series = TimelineSampler.sample(t);
        assertEquals(t.slices.size(), series.t.size());
        for (int i = 0; i < t.slices.size(); i++) {
            assertEquals(Integer.valueOf(i), series.t.get(i));
            double cpu = 0;
            double mem = 0;
            for (Load l : t.slices.get(i).loads) {
                cpu += l.cpu;
                mem += l.memGb;
            }
            assertEquals(ProfilingUtil.round(cpu, 3), series.cpu.get(i), 0);
            assertEquals(ProfilingUtil.round(mem, 3), series.memGb.get(i), 0);
            assertEquals(ProfilingUtil.round(t.slices.get(i).globalDiskGb, 3), series.diskGb.get(i), 0);
        }
    }

    @Test
    public void testALongTimelineIsAveragedIntoAtMost600PointsRoundedToThreeDecimals() throws IOException {
        Timeline t = timeline(2500);
        int n = t.slices.size();
        assertTrue(n > 1200);
        int bucket = (int) Math.ceil(n / (double) TimelineSampler.MAX_POINTS);
        TimelineSeriesDTO series = TimelineSampler.sample(t);
        assertTrue(series.t.size() <= TimelineSampler.MAX_POINTS);
        assertEquals((n + bucket - 1) / bucket, series.t.size());
        assertEquals(series.t.size(), series.cpu.size());
        assertEquals(series.t.size(), series.memGb.size());
        assertEquals(series.t.size(), series.diskGb.size());
        for (int p = 0; p < series.t.size(); p++) {
            int from = p * bucket;
            int to = Math.min(n, from + bucket);
            assertEquals(Integer.valueOf(from), series.t.get(p));
            double cpu = 0;
            double mem = 0;
            double disk = 0;
            List<Slice> bucketSlices = t.slices.subList(from, to);
            for (Slice s : bucketSlices) {
                for (Load l : s.loads) {
                    cpu += l.cpu;
                    mem += l.memGb;
                }
                disk += s.globalDiskGb;
            }
            assertEquals(ProfilingUtil.round(cpu / bucketSlices.size(), 3), series.cpu.get(p), 0);
            assertEquals(ProfilingUtil.round(mem / bucketSlices.size(), 3), series.memGb.get(p), 0);
            assertEquals(ProfilingUtil.round(disk / bucketSlices.size(), 3), series.diskGb.get(p), 0);
            assertTrue(hasAtMost3Decimals(series.cpu.get(p)) && hasAtMost3Decimals(series.memGb.get(p))
                    && hasAtMost3Decimals(series.diskGb.get(p)));
        }
    }
}
