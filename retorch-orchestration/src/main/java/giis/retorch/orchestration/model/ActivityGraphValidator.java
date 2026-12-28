/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import giis.retorch.orchestration.exception.InvalidPlanException;

/** Validates the activity graph by identity and groups its activities by stage. */
final class ActivityGraphValidator {
	private ActivityGraphValidator() {
	}

	static Map<Integer, LinkedList<Activity>> validateAndGroup(List<Activity> activities) throws InvalidPlanException {
		Set<Activity> known = identitySet(activities);
		List<String> problems = unknownPredecessors(activities, known);
		if (!hasInitialActivity(activities)) {
			problems.add("There is no initial activity (every activity has predecessors)");
		}
		throwIfInvalid(problems);

		Map<Activity, Integer> stages = computeStages(activities);
		List<Activity> unreachable = new ArrayList<>();
		Map<Integer, LinkedList<Activity>> byStage = new HashMap<>();
		for (Activity activity : activities) {
			Integer stage = stages.get(activity);
			if (stage == null) {
				unreachable.add(activity);
			} else {
				byStage.computeIfAbsent(stage, key -> new LinkedList<>()).add(activity);
			}
		}
		if (!unreachable.isEmpty()) {
			problems.add("The activities form a cycle or depend on one: " + describeAll(unreachable));
		}
		throwIfInvalid(problems);
		return byStage;
	}

	private static void throwIfInvalid(List<String> problems) throws InvalidPlanException {
		if (!problems.isEmpty()) {
			throw new InvalidPlanException("The execution plan is not valid", problems);
		}
	}

	private static Set<Activity> identitySet(List<Activity> activities) {
		Set<Activity> set = Collections.newSetFromMap(new IdentityHashMap<Activity, Boolean>());
		set.addAll(activities);
		return set;
	}

	private static boolean hasInitialActivity(List<Activity> activities) {
		for (Activity activity : activities) {
			if (activity.getListPredecessors().isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** One message for every predecessor that is not one of the listed activities. */
	private static List<String> unknownPredecessors(List<Activity> activities, Set<Activity> known) {
		List<String> problems = new ArrayList<>();
		for (Activity activity : activities) {
			for (Activity predecessor : activity.getListPredecessors()) {
				if (!known.contains(predecessor)) {
					problems.add(String.format("%s has the predecessor %s that is not part of the plan",
							describe(activity), describe(predecessor)));
				}
			}
		}
		return problems;
	}

	private static String describeAll(List<Activity> activities) {
		StringBuilder text = new StringBuilder();
		for (Activity activity : activities) {
			text.append(text.length() == 0 ? "" : ", ").append(describe(activity));
		}
		return text.toString();
	}

	/**
	 * The stage of every activity that can start: 0 without predecessors, otherwise one more than the highest stage of
	 * its predecessors. Activities on a cycle (or depending on one) get no stage.
	 */
	private static Map<Activity, Integer> computeStages(List<Activity> activities) {
		Map<Activity, Integer> stage = new IdentityHashMap<>();
		boolean progress = true;
		while (progress) {
			progress = false;
			for (Activity activity : activities) {
				if (!stage.containsKey(activity)) {
					Integer level = levelOf(activity, stage);
					if (level != null) {
						stage.put(activity, level);
						progress = true;
					}
				}
			}
		}
		return stage;
	}

	/** One more than the highest stage of the predecessors, or null while one of them has no stage yet. */
	private static Integer levelOf(Activity activity, Map<Activity, Integer> stage) {
		int level = 0;
		for (Activity predecessor : activity.getListPredecessors()) {
			Integer predecessorStage = stage.get(predecessor);
			if (predecessorStage == null) {
				return null;
			}
			level = Math.max(level, predecessorStage + 1);
		}
		return level;
	}

	private static String describe(Activity activity) {
		TJob tJob = activity.getTJob();
		if (tJob.getListTestCases().isEmpty()) {
			return "the gateway activity of the resources " + resourceIds(tJob);
		}
		List<String> tests = new ArrayList<>();
		for (TestCase testCase : tJob.getListTestCases()) {
			tests.add(testCase.getName());
		}
		return "the activity with the tests " + tests;
	}

	private static List<String> resourceIds(TJob tJob) {
		List<String> ids = new ArrayList<>();
		for (Resource resource : tJob.getListResourceClasses()) {
			ids.add(resource.getResourceID());
		}
		return ids;
	}
}

