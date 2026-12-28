/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TJob;
import giis.retorch.orchestration.model.TestCase;
import org.apache.commons.collections4.CollectionUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Builds activities and resource dependencies between adjacent schedule moments. */
final class ActivityBuilder {

	private ActivityBuilder() {
	}

	static List<Activity> build(Scheduling schedule) {
		List<Activity> result = new ArrayList<>();
		List<Activity> previousActivities = Collections.emptyList();
		List<Resource> previousResources = Collections.emptyList();
		Map<Integer, ScheduleStruct> moments = schedule.getListMoments();
		for (int time = 1; time <= moments.size(); time++) {
			ScheduleStruct moment = moments.get(time);
			List<Activity> currentActivities = new ArrayList<>();
			List<Activity> usedPredecessors = new ArrayList<>();
			for (TJob job : moment.getListTJobs()) {
				Activity activity = new Activity(job);
				if (!previousActivities.isEmpty()) {
					addPredecessors(activity, previousResources,
							CollectionUtils.subtract(previousActivities, usedPredecessors));
				}
				currentActivities.add(activity);
				usedPredecessors.addAll(activity.getListPredecessors());
			}
			result.addAll(currentActivities);
			previousActivities = currentActivities;
			previousResources = moment.getResourcesAvailable();
		}
		result.sort(Comparator.comparing(ActivityBuilder::testNames)
				.thenComparing(ActivityBuilder::resourceIds));
		return result;
	}

	// Preserve the list delimiters that determine the order of prefix names (e.g. test1 and test10).
	// Test names are unique in a validated system. Sorting never needs to walk the predecessor graph.
	private static String testNames(Activity activity) {
		return activity.getTJob().getListTestCases().stream().map(TestCase::getName)
				.collect(Collectors.joining(", ", "[", "]"));
	}

	private static String resourceIds(Activity activity) {
		return activity.getTJob().getListResourceClasses().stream().map(Resource::getResourceID)
				.collect(Collectors.joining(", ", "[", "]"));
	}

	private static void addPredecessors(Activity activity, List<Resource> available,
			Collection<Activity> candidates) {
		Collection<Resource> needed = CollectionUtils.subtract(activity.getTJob().getListResourceClasses(), available);
		for (Resource resource : needed) {
			for (Activity candidate : candidates) {
				if (candidate.isUsingTheSameResource(resource)) {
					activity.addPredecessor(candidate);
					break;
				}
			}
		}
	}
}
