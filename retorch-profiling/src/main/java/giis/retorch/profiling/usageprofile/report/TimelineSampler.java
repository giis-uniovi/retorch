/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.measurement.TimelineSeriesDTO;
import giis.retorch.profiling.usageprofile.measurement.Load;
import giis.retorch.profiling.usageprofile.measurement.Slice;
import giis.retorch.profiling.usageprofile.measurement.Timeline;

import java.util.ArrayList;
import java.util.List;

/** Reduces the timeline of the execution to the series drawn by the page. */
final class TimelineSampler {

    static final int MAX_POINTS = 600;

    private TimelineSampler() {
    }

    /** Total CPU/memory/global disk (shared images once) per second, averaged into at most {@value #MAX_POINTS} points, 3 decimals. */
    static TimelineSeriesDTO sample(Timeline timeline) {
        List<Slice> slices = timeline.slices;
        int bucket = Math.max(1, (int) Math.ceil(slices.size() / (double) MAX_POINTS));
        List<Integer> t = new ArrayList<>();
        List<Double> cpu = new ArrayList<>();
        List<Double> mem = new ArrayList<>();
        List<Double> disk = new ArrayList<>();
        for (int from = 0; from < slices.size(); from += bucket) {
            int to = Math.min(slices.size(), from + bucket);
            double c = 0;
            double m = 0;
            double d = 0;
            for (Slice slice : slices.subList(from, to)) {
                for (Load l : slice.loads) {
                    c += l.cpu;
                    m += l.memGb;
                }
                d += slice.globalDiskGb;
            }
            int n = to - from;
            t.add(from);
            cpu.add(ProfilingUtil.round(c / n, 3));
            mem.add(ProfilingUtil.round(m / n, 3));
            disk.add(ProfilingUtil.round(d / n, 3));
        }
        return new TimelineSeriesDTO(t, cpu, mem, disk);
    }
}
