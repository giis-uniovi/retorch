/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import giis.retorch.profiling.usageprofile.measurement.UsageData.ContainerInfo;
import giis.retorch.profiling.usageprofile.measurement.UsageData.Sample;
import giis.retorch.profiling.usageprofile.measurement.UsageData.Window;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resamples the usage data at one second; each container keeps its last sample until a newer one arrives.
 * <p>
 * Storage rule: per TJob and second, {@code sum(writable layers) + sum(volumes) + sum(images of the DISTINCT images)} of
 * the containers that exist at that second. That is the footprint of ONE TJob ({@link Load#diskGb}). The GLOBAL disk of a
 * second ({@link Slice#globalDiskGb}) adds {@code layers + volumes} of all the running TJobs but counts each distinct image
 * (by name; the largest size if it differs) once: Docker stores the layers of an image once per host. That also holds for
 * the containers that several TJobs share (the browsers): every TJob row carries the full image size, so the image is
 * counted once.
 */
final class TimelineBuilder {

    private final UsageData data;
    private final Map<List<Sample>, SampleCursor> cursors = new IdentityHashMap<>();

    private TimelineBuilder(UsageData data) {
        this.data = data;
    }

    static Timeline build(UsageData data) {
        return new TimelineBuilder(data).build();
    }

    private Timeline build() {
        double start = startSec();
        int n = (int) Math.ceil(endSec() - start) + 1;
        List<Slice> slices = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            slices.add(sliceAt(start + i));
        }
        return new Timeline(start, slices);
    }

    /** First second covered by the TJob windows and the COI lifecycle. */
    private double startSec() {
        double start = Double.POSITIVE_INFINITY;
        for (Window w : data.windows) {
            start = Math.min(start, w.setupStart);
        }
        return data.coi == null ? start : Math.min(start, data.coi.setupStart);
    }

    /** Last second covered by the TJob windows and the COI lifecycle. */
    private double endSec() {
        double end = Double.NEGATIVE_INFINITY;
        for (Window w : data.windows) {
            end = Math.max(end, w.teardownEnd);
        }
        return data.coi == null ? end : Math.max(end, data.coi.teardownEnd);
    }

    private Slice sliceAt(double t) {
        List<Load> loads = new ArrayList<>();
        SliceStorage storage = new SliceStorage();
        for (Window w : data.windows) {
            Load load = loadAt(w, t, storage);
            if (load != null) {
                loads.add(load);
            }
        }
        return new Slice(data.coi == null ? null : data.coi.phaseAt(t), loads, storage.globalDiskGb());
    }

    /** The resources used by a TJob at second {@code t}, or null if it is not running or has no samples. */
    private Load loadAt(Window w, double t, SliceStorage storage) {
        Phase phase = w.phaseAt(t);
        Map<String, List<Sample>> byContainer = data.samples.getOrDefault(w.tjob, Collections.emptyMap());
        Map<String, ContainerInfo> infos = data.containerInfo.getOrDefault(w.tjob, Collections.emptyMap());
        if (phase == null || (byContainer.isEmpty() && infos.isEmpty())) {
            return null;
        }
        double cpu = 0;
        double memGb = 0;
        double diskGb = 0;
        for (List<Sample> samples : byContainer.values()) {
            Sample s = cursors.computeIfAbsent(samples, SampleCursor::new).at(t);
            if (s != null) {
                cpu += s.cpu;
                memGb += s.memGb;
                diskGb += s.diskGb;
            }
        }
        diskGb = storage.recordTJob(diskGb, byContainer, infos, t);
        return new Load(w.tjob, phase, cpu, memGb, diskGb);
    }

    /** Advances through chronologically ordered samples as the timeline progresses. */
    private static final class SampleCursor {
        private final List<Sample> samples;
        private int index = -1;

        SampleCursor(List<Sample> samples) {
            this.samples = samples;
        }

        Sample at(double sec) {
            while (index + 1 < samples.size() && samples.get(index + 1).sec <= sec) {
                index++;
            }
            return index < 0 ? null : samples.get(index);
        }
    }
}
