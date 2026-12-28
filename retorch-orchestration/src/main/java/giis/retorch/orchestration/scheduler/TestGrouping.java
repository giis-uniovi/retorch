/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.model.AccessMode;
import giis.retorch.orchestration.model.AccessModeTypes;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TGroup;
import giis.retorch.orchestration.model.TestCase;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Builds resource combinations and groups tests by resources and access mode. */
final class TestGrouping {

	private TestGrouping() {
	}

	// Retain the original separators for groups with a common prefix. This order breaks cost ties.
	static String resourceOrder(TGroup group) {
		return group.getTGroupResources().stream().map(Resource::getResourceID)
				.collect(Collectors.joining("\n ", "", "\n }"));
	}

	static String testOrder(TGroup group) {
		return group.getTGroupTestCases().stream().map(TestCase::getName)
				.collect(Collectors.joining(" \n", "", " \n}"));
	}

	static List<List<Resource>> resourceOptions(TestCase testCase, Map<String, Resource> available,
			Consumer<String> missingResource) {
		List<Resource> required = testCase.getAccessMode().stream().map(AccessMode::getResource)
				.sorted(Comparator.comparing(Resource::getResourceID)).collect(Collectors.toList());
		List<List<Resource>> options = new ArrayList<>();
		for (Resource resource : required) {
			String id = resource.getResourceID();
			if (!available.containsKey(id)) {
				missingResource.accept(id);
				continue;
			}
			List<Resource> alternatives = new ArrayList<>();
			alternatives.add(available.get(id));
			resource.getReplaceable().stream().filter(available::containsKey).map(available::get)
					.forEach(alternatives::add);
			options.add(alternatives);
		}
		return options;
	}

	static <T> List<List<T>> cartesianProduct(List<List<T>> lists) {
		List<List<T>> result = new LinkedList<>();
		if (lists.isEmpty()) {
			result.add(new ArrayList<>());
			return result;
		}
		List<List<T>> suffixes = cartesianProduct(lists.subList(1, lists.size()));
		for (T first : lists.get(0)) {
			for (List<T> suffix : suffixes) {
				List<T> combination = new LinkedList<>();
				combination.add(first);
				combination.addAll(suffix);
				result.add(combination);
			}
		}
		return result;
	}

	static void addTest(TestCase testCase, Map<String, TGroup> groups, List<Resource> resources) {
		boolean writes = testCase.getAccessMode().stream().map(AccessMode::getType)
				.anyMatch(TestGrouping::isWrite);
		String resourceIds = resources.stream().map(Resource::getResourceID).sorted().collect(Collectors.joining(" "));
		String key = (writes ? "WRITE-" : "READ-") + resourceIds;
		TGroup group = groups.computeIfAbsent(key, ignored -> createGroup(resources));
		group.addTestCase(testCase);
	}

	private static boolean isWrite(AccessModeTypes mode) {
		return mode != null && (mode.getAccessModeType() == AccessModeTypes.type.READWRITE
				|| mode.getAccessModeType() == AccessModeTypes.type.WRITEONLY);
	}

	private static TGroup createGroup(List<Resource> resources) {
		TGroup group = new TGroup();
		for (Resource resource : resources) {
			if (!group.getTGroupResources().contains(resource)) {
				group.addResource(resource);
			}
		}
		return group;
	}
}
