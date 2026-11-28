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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Resamples the usage data at one second; each container keeps its last sample until a newer one arrives.
 * <p>
 * Storage rule: per TJob and second, {@code sum(writable layers) + sum(volumes) + sum(images of the DISTINCT images)} of
 * the containers that exist at that second. That is the footprint of ONE TJob ({@link Load#diskGb}). The GLOBAL disk of a
 * second ({@link Slice#globalDiskGb}) adds {@code layers + volumes} of all the running TJobs but counts each distinct image
 * (by name; the largest size if it differs) once: Docker stores the layers of an image once per host. A container that
 * several TJobs share (the browsers: the same container name in the rows of each TJob, with the image size already divided
 * among them) contributes the sum of its rows, i.e. the whole image.
 */
final class TimelineBuilder {

    private final UsageData data;
    private final Map<String, int[]> cursors = new HashMap<>(); // "tjob|container" -> index of the last used sample

    private TimelineBuilder(UsageData data) {
        this.data = data;
    }

    static Timeline build(UsageData data) {
        return new TimelineBuilder(data).build();
    }

    private Timeline build() {
        double[] range = timeRange();
        double start = range[0];
        int n = (int) Math.ceil(range[1] - start) + 1;
        List<Slice> slices = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            slices.add(sliceAt(start + i));
        }
        return new Timeline(start, slices);
    }

    /** First and last second covered by the TJob windows and the COI lifecycle. */
    private double[] timeRange() {
        double start = Double.POSITIVE_INFINITY;
        double end = Double.NEGATIVE_INFINITY;
        for (Window w : data.windows) {
            start = Math.min(start, w.bounds[0]);
            end = Math.max(end, w.bounds[3]);
        }
        if (data.hasCoi()) {
            start = Math.min(start, data.coiSetupStart);
            end = Math.max(end, data.coiTeardownEnd);
        }
        return new double[]{start, end};
    }

    private Slice sliceAt(double t) {
        List<Load> loads = new ArrayList<>();
        double ownGb = 0;
        Map<String, Map<String, Double>> images = new HashMap<>(); // image -> container -> size (rows of all the TJobs)
        for (Window w : data.windows) {
            Map<String, Double> tjobImages = new HashMap<>();
            List<ImageUse> uses = new ArrayList<>();
            Load load = loadAt(w, t, tjobImages, uses);
            if (load != null) {
                loads.add(load);
                double imagesGb = 0;
                for (double gb : tjobImages.values()) {
                    imagesGb += gb;
                }
                ownGb += load.diskGb - imagesGb;
                for (ImageUse u : uses) {
                    images.computeIfAbsent(u.image, k -> new HashMap<>()).merge(u.container, u.gb, Double::sum);
                }
            }
        }
        double globalDiskGb = ownGb;
        for (Map<String, Double> byContainer : images.values()) {
            globalDiskGb += Collections.max(byContainer.values());
        }
        return new Slice(coiPhaseAt(t), loads, globalDiskGb);
    }

    private String coiPhaseAt(double t) {
        if (t >= data.coiSetupStart && t < data.coiSetupEnd) {
            return Phase.COI_SETUP.label();
        }
        return t >= data.coiTeardownStart && t <= data.coiTeardownEnd ? Phase.COI_TEARDOWN.label() : null;
    }

    /** The resources used by a TJob at second {@code t}, or null if it is not running or has no samples. */
    private Load loadAt(Window w, double t, Map<String, Double> images, List<ImageUse> uses) {
        String phase = w.phaseAt(t);
        Map<String, List<Sample>> byContainer = data.samples.getOrDefault(w.tjob, Collections.emptyMap());
        Map<String, ContainerInfo> infos = data.containerInfo.getOrDefault(w.tjob, Collections.emptyMap());
        if (phase == null || (byContainer.isEmpty() && infos.isEmpty())) {
            return null;
        }
        double cpu = 0;
        double memGb = 0;
        double diskGb = 0;
        for (Map.Entry<String, List<Sample>> e : byContainer.entrySet()) {
            Sample s = latestSample(w.tjob + "|" + e.getKey(), e.getValue(), t);
            if (s != null) {
                cpu += s.cpu;
                memGb += s.memGb;
                diskGb += s.diskGb;
            }
        }
        diskGb += imagesAndVolumesGb(byContainer, infos, t, images, uses);
        return new Load(w.tjob, phase, cpu, memGb, diskGb);
    }

    /**
     * Storage of the volumes and the images of the containers that already exist at {@code t} (from their first
     * appearance on; like the samples they are held until the end of the TJob). A shared image counts once. The distinct
     * images found are returned in {@code images} (name to size) and every container with its image in {@code uses}, for
     * the global disk.
     */
    private static double imagesAndVolumesGb(Map<String, List<Sample>> byContainer, Map<String, ContainerInfo> infos,
                                             double t, Map<String, Double> images,
                                             List<ImageUse> uses) {
        double gb = 0;
        for (Map.Entry<String, ContainerInfo> e : infos.entrySet()) {
            ContainerInfo info = e.getValue();
            List<Sample> list = byContainer.get(e.getKey());
            double first = list == null || list.isEmpty() ? info.firstSeen : Math.min(info.firstSeen, list.get(0).sec);
            if (t < first) {
                continue;
            }
            gb += info.volumeGb;
            uses.add(new ImageUse(info.image, e.getKey(), info.imageGb));
            Double known = images.get(info.image);
            if (known == null) {
                gb += info.imageGb;
                images.put(info.image, info.imageGb);
            } else if (info.imageGb > known) {
                gb += info.imageGb - known;
                images.put(info.image, info.imageGb);
            }
        }
        return gb;
    }

    private Sample latestSample(String key, List<Sample> list, double t) {
        int[] cur = cursors.computeIfAbsent(key, k -> new int[]{-1});
        while (cur[0] + 1 < list.size() && list.get(cur[0] + 1).sec <= t) {
            cur[0]++;
        }
        return cur[0] >= 0 ? list.get(cur[0]) : null;
    }

    /** The image of one container (rows of the same container in several TJobs share its name). */
    private static final class ImageUse {
        final String image;
        final String container;
        final double gb;

        ImageUse(String image, String container, double gb) {
            this.image = image;
            this.container = container;
            this.gb = gb;
        }
    }
}
