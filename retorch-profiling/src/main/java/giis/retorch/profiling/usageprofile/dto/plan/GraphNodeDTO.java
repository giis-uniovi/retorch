/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.plan;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.measurement.ContainerUsageDTO;
import java.util.List;

/**
 * One TJob of the execution graph, as the usage profile receives it. The measured fields are {@code null} when the TJob has no
 * measurements. Immutable; the field names are the JSON contract.
 */
public final class GraphNodeDTO {
    public final String id;
    public final int stage;
    public final List<String> resources;
    /** Tests executed, as {@code Class#method}. */
    public final List<String> tests;
    /** Ids of the TJobs that must finish before this one. */
    public final List<String> predecessors;
    /** Seconds from the start of the execution to the start of the TJob set-up. */
    public final Double startSec;
    public final Double setupSec;
    public final Double execSec;
    public final Double teardownSec;
    /** Highest CPU (cores) used by the TJob. */
    public final Double peakCpu;
    /** Highest memory (GB) used by the TJob. */
    public final Double peakMemGb;
    /** Usage per container, sorted by name; empty when there is no container information. Never null. */
    public final List<ContainerUsageDTO> containers;

    /** The measured values of a TJob, all nullable (not part of the JSON: it only groups constructor arguments). */
    public static final class Measured {
        private static final Measured NONE = new Measured(null, null, null, null, null, null);

        private final Double startSec;
        private final Double setupSec;
        private final Double execSec;
        private final Double teardownSec;
        private final Double peakCpu;
        private final Double peakMemGb;

        public Measured(Double startSec, Double setupSec, Double execSec, Double teardownSec, Double peakCpu,
                        Double peakMemGb) {
            this.startSec = startSec;
            this.setupSec = setupSec;
            this.execSec = execSec;
            this.teardownSec = teardownSec;
            this.peakCpu = peakCpu;
            this.peakMemGb = peakMemGb;
        }

        /** The TJob has no measurements. */
        public static Measured none() {
            return NONE;
        }
    }

    /** Plan data of a node plus its measured values and its containers ({@code null} means none). */
    public GraphNodeDTO(String id, int stage, List<String> resources, List<String> tests, List<String> predecessors,
                        Measured measured, List<ContainerUsageDTO> containers) {
        this.id = id;
        this.stage = stage;
        this.resources = ProfilingUtil.immutableCopy(resources);
        this.tests = ProfilingUtil.immutableCopy(tests);
        this.predecessors = ProfilingUtil.immutableCopy(predecessors);
        this.startSec = measured.startSec;
        this.setupSec = measured.setupSec;
        this.execSec = measured.execSec;
        this.teardownSec = measured.teardownSec;
        this.peakCpu = measured.peakCpu;
        this.peakMemGb = measured.peakMemGb;
        this.containers = ProfilingUtil.immutableCopy(containers);
    }
}
