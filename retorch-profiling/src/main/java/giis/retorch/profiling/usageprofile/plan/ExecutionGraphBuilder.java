/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.plan;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.measurement.ContainerUsageDTO;
import giis.retorch.profiling.usageprofile.dto.plan.ExecutionGraphDTO;
import giis.retorch.profiling.usageprofile.dto.plan.GraphNodeDTO;
import giis.retorch.profiling.usageprofile.measurement.TJobMetrics;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Merges the plan (which TJobs exist and how they depend on each other) with their measurements. */
public final class ExecutionGraphBuilder {

    private ExecutionGraphBuilder() {
    }

    /**
     * @param plan       TJobs of the plan; it is the source of truth for the nodes
     * @param metrics    measurements by lower case TJob id; TJobs missing here keep {@code null} values
     * @param containers usage per container by lower case TJob id; TJobs missing here get an empty list
     */
    public static ExecutionGraphDTO build(ExecutionPlan plan, Map<String, TJobMetrics> metrics,
                                          Map<String, List<ContainerUsageDTO>> containers) {
        List<GraphNodeDTO> nodes = new ArrayList<>();
        for (PlanNode p : plan.nodes()) {
            String key = ProfilingUtil.lower(p.id);
            TJobMetrics m = metrics.get(key);
            nodes.add(new GraphNodeDTO(p.id, p.stage, p.resources, p.tests, p.predecessors,
                    m == null ? null : m.startSec, m == null ? null : m.setupSec, m == null ? null : m.execSec,
                    m == null ? null : m.teardownSec, m == null ? null : m.peakCpu, m == null ? null : m.peakMemGb,
                    containers.get(key)));
        }
        return new ExecutionGraphDTO(nodes);
    }
}
