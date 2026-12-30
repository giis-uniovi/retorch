/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.cost;

import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Selects fitting VM shapes and storage for a provider and region. */
final class VmSelection {
	private static final int VMS_PER_REGION = 3;
	final String provider;
	final String region;
	private final List<PriceCatalog.VmOffer> offers = new ArrayList<>();

	private VmSelection(String provider, String region) {
		this.provider = provider;
		this.region = region;
	}

	/** Groups offers in the order each provider and region first appears. */
	static Iterable<VmSelection> byProviderRegion(PriceCatalog catalog) {
		Map<List<String>, VmSelection> groups = new LinkedHashMap<>();
		for (PriceCatalog.VmOffer vm : catalog.vms) {
			groups.computeIfAbsent(Arrays.asList(vm.provider, vm.region), k -> new VmSelection(vm.provider, vm.region))
					.offers.add(vm);
		}
		return groups.values();
	}

	List<PriceCatalog.VmOffer> cheapestFittingShapes(double peakCpu, double peakMemGb) {
		List<PriceCatalog.VmOffer> fitting = new ArrayList<>();
		for (PriceCatalog.VmOffer vm : offers) {
			if (vm.vcpu >= peakCpu && vm.memGb >= peakMemGb) {
				fitting.add(vm);
			}
		}
		fitting.sort(Comparator.comparingDouble(v -> v.hourly));
		List<PriceCatalog.VmOffer> chosen = new ArrayList<>();
		Set<String> shapes = new HashSet<>();
		for (PriceCatalog.VmOffer vm : fitting) {
			if (chosen.size() == VMS_PER_REGION) {
				break;
			}
			if (shapes.add(vm.vcpu + "/" + vm.memGb)) {
				chosen.add(vm);
			}
		}
		return chosen;
	}

	PriceCatalog.StorageRate cheapestStorage(PriceCatalog catalog) {
		PriceCatalog.StorageRate best = null;
		for (PriceCatalog.StorageRate rate : catalog.storage) {
			if (rate.provider.equals(provider) && rate.region.equals(region)
					&& (best == null || rate.gbMonth < best.gbMonth)) {
				best = rate;
			}
		}
		return best;
	}
}
