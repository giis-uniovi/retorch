/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

/** Duration of the phases (seconds) and peak usage of one TJob; the peaks are null if the TJob has no samples. Immutable. */
public final class TJobMetrics {
    /** Seconds from the start of the timeline to the start of the TJob set-up. */
    public final double startSec;
    public final double setupSec;
    public final double execSec;
    public final double teardownSec;
    public final Double peakCpu;
    public final Double peakMemGb;

    TJobMetrics(double startSec, double setupSec, double execSec, double teardownSec, Double peakCpu, Double peakMemGb) {
        this.startSec = startSec;
        this.setupSec = setupSec;
        this.execSec = execSec;
        this.teardownSec = teardownSec;
        this.peakCpu = peakCpu;
        this.peakMemGb = peakMemGb;
    }

    /** Values in the order start, setup, exec, teardown, peak CPU, peak memory. */
    public Double[] toArray() {
        return new Double[]{startSec, setupSec, execSec, teardownSec, peakCpu, peakMemGb};
    }
}
