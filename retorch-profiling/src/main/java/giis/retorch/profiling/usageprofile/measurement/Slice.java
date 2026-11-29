/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One second of the execution: the COI phase (or null), the loads of the TJobs running at that moment and the global disk
 * (GB): layers and volumes of every TJob plus each distinct image once, however many TJobs use it. Immutable.
 */
public final class Slice {
    public final Phase coiPhase;
    public final List<Load> loads;
    public final double globalDiskGb;

    Slice(Phase coiPhase, List<Load> loads, double globalDiskGb) {
        this.globalDiskGb = globalDiskGb;
        this.coiPhase = coiPhase;
        this.loads = Collections.unmodifiableList(new ArrayList<>(loads));
    }
}
