/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import giis.retorch.profiling.usageprofile.measurement.UsageData.ContainerInfo;
import giis.retorch.profiling.usageprofile.measurement.UsageData.Sample;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Counts writable layers and volumes per TJob and shares images by name across the slice. */
final class SliceStorage {
	private final Map<String, Double> globalImages = new HashMap<>();
	private double ownGb;

	double recordTJob(double layersGb, Map<String, List<Sample>> samples, Map<String, ContainerInfo> containers,
			double sec) {
		Map<String, Double> images = new HashMap<>();
		double volumesGb = 0;
		for (Map.Entry<String, ContainerInfo> entry : containers.entrySet()) {
			ContainerInfo info = entry.getValue();
			List<Sample> history = samples.get(entry.getKey());
			double firstSeen = history == null || history.isEmpty() ? info.firstSeen
					: Math.min(info.firstSeen, history.get(0).sec);
			if (sec < firstSeen) {
				continue;
			}
			volumesGb += info.volumeGb;
			images.merge(info.image, info.imageGb, Math::max);
			globalImages.merge(info.image, info.imageGb, Math::max);
		}
		double exclusiveGb = layersGb + volumesGb;
		ownGb += exclusiveGb;
		return exclusiveGb + total(images);
	}

	double globalDiskGb() {
		return ownGb + total(globalImages);
	}

	/** Plain addition: DoubleStream.sum() compensates the rounding and could change the last digits. */
	private static double total(Map<String, Double> images) {
		double total = 0;
		for (double imageGb : images.values()) {
			total += imageGb;
		}
		return total;
	}
}
