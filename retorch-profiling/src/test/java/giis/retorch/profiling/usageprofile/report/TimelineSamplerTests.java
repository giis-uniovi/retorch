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

    /** One point per second up to 600 seconds; a longer timeline is averaged into at most 600 points. */
    @Test
    public void testTheSeriesHasTheAveragesOfAtMost600PointsRoundedToThreeDecimals() throws IOException {
        for (int[] expected : new int[][]{{200, 1}, {2500, 5}}) { // seconds of the timeline, seconds of each point
            Timeline t = timeline(expected[0]);
            int n = t.slices.size();
            int bucket = expected[1];
            TimelineSeriesDTO series = TimelineSampler.sample(t);
            assertEquals((n + bucket - 1) / bucket, series.t.size());
            assertTrue(series.t.size() <= TimelineSampler.MAX_POINTS);
            for (int p = 0; p < series.t.size(); p++) {
                List<Slice> slices = t.slices.subList(p * bucket, Math.min(n, (p + 1) * bucket));
                double cpu = 0;
                double mem = 0;
                double disk = 0;
                for (Slice s : slices) {
                    for (Load l : s.loads) {
                        cpu += l.cpu;
                        mem += l.memGb;
                    }
                    disk += s.globalDiskGb;
                }
                assertEquals(Integer.valueOf(p * bucket), series.t.get(p));
                assertEquals(ProfilingUtil.round(cpu / slices.size(), 3), series.cpu.get(p), 0);
                assertEquals(ProfilingUtil.round(mem / slices.size(), 3), series.memGb.get(p), 0);
                assertEquals(ProfilingUtil.round(disk / slices.size(), 3), series.diskGb.get(p), 0);
            }
        }
    }
}
