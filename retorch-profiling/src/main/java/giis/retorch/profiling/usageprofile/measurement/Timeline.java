/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** The resampled execution; {@code slices.get(i)} describes the second {@code startSec + i}. Immutable. */
public final class Timeline {
    public final double startSec;
    public final List<Slice> slices;

    Timeline(double startSec, List<Slice> slices) {
        this.startSec = startSec;
        this.slices = Collections.unmodifiableList(new ArrayList<>(slices));
    }

    /** Highest simultaneous CPU (cores) of the running TJobs. */
    public double peakCpu() {
        return peakOfLoads(l -> l.cpu);
    }

    /** Highest simultaneous memory (GB) of the running TJobs. */
    public double peakMemGb() {
        return peakOfLoads(l -> l.memGb);
    }

    /** Highest global disk (GB, {@link Slice#globalDiskGb}): a shared image counts once. */
    public double peakDiskGb() {
        double peak = 0;
        for (Slice s : slices) {
            peak = Math.max(peak, s.globalDiskGb);
        }
        return peak;
    }

    private double peakOfLoads(ToDoubleFunction<Load> resource) {
        double peak = 0;
        for (Slice s : slices) {
            double sum = 0;
            for (Load l : s.loads) {
                sum += resource.applyAsDouble(l);
            }
            peak = Math.max(peak, sum);
        }
        return peak;
    }
}
