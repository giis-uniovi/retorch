/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.plan;

import giis.retorch.profiling.usageprofile.dto.measurement.ContainerUsageDTO;
import java.util.ArrayList;
import java.util.Collections;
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

    /** Plan data of a node plus its (nullable) measured values and its containers ({@code null} means none). */
    public GraphNodeDTO(String id, int stage, List<String> resources, List<String> tests, List<String> predecessors,
                        Double startSec, Double setupSec, Double execSec, Double teardownSec, Double peakCpu,
                        Double peakMemGb, List<ContainerUsageDTO> containers) {
        this.id = id;
        this.stage = stage;
        this.resources = Collections.unmodifiableList(new ArrayList<>(resources));
        this.tests = Collections.unmodifiableList(new ArrayList<>(tests));
        this.predecessors = Collections.unmodifiableList(new ArrayList<>(predecessors));
        this.startSec = startSec;
        this.setupSec = setupSec;
        this.execSec = execSec;
        this.teardownSec = teardownSec;
        this.peakCpu = peakCpu;
        this.peakMemGb = peakMemGb;
        this.containers = containers == null ? Collections.<ContainerUsageDTO>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(containers));
    }
}
