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
		double imagesAndVolumesGb = 0;
		for (Map.Entry<String, ContainerInfo> entry : containers.entrySet()) {
			ContainerInfo info = entry.getValue();
			List<Sample> history = samples.get(entry.getKey());
			double firstSeen = history == null || history.isEmpty() ? info.firstSeen
					: Math.min(info.firstSeen, history.get(0).sec);
			if (sec < firstSeen) {
				continue;
			}
			imagesAndVolumesGb += info.volumeGb;
			globalImages.merge(info.image, info.imageGb, Math::max);
			Double known = images.get(info.image);
			if (known == null) {
				imagesAndVolumesGb += info.imageGb;
				images.put(info.image, info.imageGb);
			} else if (info.imageGb > known) {
				imagesAndVolumesGb += info.imageGb - known;
				images.put(info.image, info.imageGb);
			}
		}
		double tjobGb = layersGb + imagesAndVolumesGb;
		double tjobImagesGb = 0;
		for (double imageGb : images.values()) {
			tjobImagesGb += imageGb;
		}
		ownGb += tjobGb - tjobImagesGb;
		return tjobGb;
	}

	double globalDiskGb() {
		double total = ownGb;
		for (double imageGb : globalImages.values()) {
			total += imageGb;
		}
		return total;
	}
}
