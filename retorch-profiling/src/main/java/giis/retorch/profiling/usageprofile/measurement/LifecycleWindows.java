/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import giis.retorch.profiling.usageprofile.measurement.UsageData.CoiWindow;
import giis.retorch.profiling.usageprofile.measurement.UsageData.Window;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Assembles lifecycle windows from exported phase intervals. */
final class LifecycleWindows {
	private static final String COI_TJOB = "COI";
	private final Map<String, Map<String, Interval>> phases = new LinkedHashMap<>();

	void add(String tjob, String phase, double start, double end) {
		phases.computeIfAbsent(tjob, k -> new HashMap<>()).put(phase, new Interval(start, end));
	}

	void populate(UsageData data, Path source) throws IOException {
		for (Map.Entry<String, Map<String, Interval>> entry : phases.entrySet()) {
			String tjob = entry.getKey();
			if (COI_TJOB.equals(tjob)) {
				data.coi = coiWindow(entry.getValue());
			} else {
				data.windows.add(tjobWindow(tjob, entry.getValue(), source));
			}
		}
		if (data.windows.isEmpty()) {
			throw new IOException("No TJob lifecycle phases found in " + source);
		}
	}

	private static CoiWindow coiWindow(Map<String, Interval> intervals) {
		Interval setup = intervals.get(Phase.COI_SETUP.label());
		Interval teardown = intervals.get(Phase.COI_TEARDOWN.label());
		return setup == null || teardown == null ? null
				: new CoiWindow(setup.start, setup.end, teardown.start, teardown.end);
	}

	private static Window tjobWindow(String tjob, Map<String, Interval> intervals, Path source) throws IOException {
		Interval setup = intervals.get(Phase.TJOB_SETUP.label());
		Interval exec = intervals.get(Phase.TJOB_TESTEXEC.label());
		Interval teardown = intervals.get(Phase.TJOB_TEARDOWN.label());
		if (setup == null || exec == null || teardown == null) {
			throw new IOException("Incomplete lifecycle phases for " + tjob + " in " + source);
		}
		return new Window(tjob, setup.start, exec.start, teardown.start, teardown.end);
	}

	private static final class Interval {
		final double start;
		final double end;

		Interval(double start, double end) {
			this.start = start;
			this.end = end;
		}
	}
}
