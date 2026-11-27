/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.measurement.ContainerUsageDTO;
import giis.retorch.profiling.usageprofile.measurement.UsageData.ContainerInfo;
import giis.retorch.profiling.usageprofile.measurement.UsageData.Sample;
import giis.retorch.profiling.usageprofile.measurement.UsageData.Window;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Per-TJob metrics (phase durations, peaks) and per-container usage computed from the usage data. */
final class TJobMetricsCalculator {

    private TJobMetricsCalculator() {
    }

    /**
     * Metrics of every TJob of the usage file by lower case TJob name: setup, test execution and teardown durations
     * (from the phase windows) and the highest CPU / memory the TJob used in {@code timeline}.
     */
    static Map<String, TJobMetrics> metrics(UsageData data, Timeline timeline) {
        Map<String, Peak> peaks = new HashMap<>();
        for (Slice slice : timeline.slices) {
            for (Load l : slice.loads) {
                peaks.computeIfAbsent(l.tjob, k -> new Peak()).add(l.cpu, l.memGb);
            }
        }
        Map<String, TJobMetrics> result = new HashMap<>();
        for (Window w : data.windows) {
            Peak peak = peaks.get(w.tjob);
            result.put(ProfilingUtil.lower(w.tjob),
                    new TJobMetrics(w.setupStart - timeline.startSec, w.execStart - w.setupStart,
                            w.teardownStart - w.execStart, w.teardownEnd - w.teardownStart,
                            peak == null ? null : peak.cpu, peak == null ? null : peak.memGb));
        }
        return result;
    }

    /**
     * Usage of every container of every TJob that has container rows and samples, by lower case TJob name, sorted by
     * container name (CPU in cores, memory and storage in GB). Other TJobs are not in the map.
     */
    static Map<String, List<ContainerUsageDTO>> containerUsage(UsageData data) {
        Map<String, List<ContainerUsageDTO>> result = new HashMap<>();
        for (Map.Entry<String, Map<String, ContainerInfo>> e : data.containerInfo.entrySet()) {
            Map<String, List<Sample>> byContainer = data.samples.getOrDefault(e.getKey(), Collections.emptyMap());
            if (byContainer.isEmpty()) {
                continue;
            }
            Set<String> names = new TreeSet<>(e.getValue().keySet());
            names.addAll(byContainer.keySet());
            List<ContainerUsageDTO> usage = new ArrayList<>();
            for (String name : names) {
                usage.add(usageOf(name, e.getValue().get(name), byContainer.get(name)));
            }
            result.put(ProfilingUtil.lower(e.getKey()), usage);
        }
        return result;
    }

    private static ContainerUsageDTO usageOf(String name, ContainerInfo info, List<Sample> list) {
        Peak peak = new Peak();
        double avgCpu = 0;
        double avgMemGb = 0;
        double layer = 0;
        if (list != null) {
            for (Sample s : list) {
                peak.add(s.cpu, s.memGb);
                avgCpu += s.cpu / list.size();
                avgMemGb += s.memGb / list.size();
                layer = Math.max(layer, s.diskGb);
            }
        }
        return new ContainerUsageDTO(name, info == null ? "" : info.image, new ContainerUsageDTO.Stats(peak.cpu, avgCpu),
                new ContainerUsageDTO.Stats(peak.memGb, avgMemGb), layer, info == null ? 0 : info.imageGb,
                info == null ? 0 : info.volumeGb);
    }

    /** The highest CPU (cores) and memory (GB) seen so far. */
    private static final class Peak {
        double cpu;
        double memGb;

        void add(double cpuValue, double memGbValue) {
            cpu = Math.max(cpu, cpuValue);
            memGb = Math.max(memGb, memGbValue);
        }
    }
}
