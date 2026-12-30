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

	static void addTest(TestCase testCase, Map<String, TGroup> groups, List<List<Resource>> options) {
		boolean writes = testCase.getAccessMode().stream().map(AccessMode::getType).anyMatch(TestGrouping::isWrite);
		visit(options, 0, new ArrayList<>(), resources -> {
			String resourceIds = resources.stream().map(Resource::getResourceID).sorted().collect(Collectors.joining(" "));
			String key = (writes ? "WRITE-" : "READ-") + resourceIds;
			TGroup group = groups.computeIfAbsent(key, ignored -> createGroup(resources));
			group.addTestCase(testCase);
		});
	}

	private static <T> void visit(List<List<T>> options, int index, List<T> combination, Consumer<List<T>> visitor) {
		if (index == options.size()) {
			visitor.accept(combination);
			return;
		}
		for (T option : options.get(index)) {
			combination.add(option);
			visit(options, index + 1, combination, visitor);
			combination.remove(combination.size() - 1);
		}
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
