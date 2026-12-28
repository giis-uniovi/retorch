/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.model.AccessMode;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.SystemUnderTest;
import giis.retorch.orchestration.model.TestCase;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Collects system validation problems in diagnostic order. */
final class SystemValidator {

	private SystemValidator() {
	}

	static List<String> findProblems(SystemUnderTest system) {
		List<String> problems = new ArrayList<>();
		if (system.getResources().isEmpty()) {
			problems.add(String.format("The number of resources in the system %s is zero", system.getName()));
		}
		if (system.getTestCases().isEmpty()) {
			problems.add(String.format("The number of test cases in the system %s is zero", system.getName()));
		}
		Set<String> duplicates = findDuplicates(system.getTestCases());
		if (!duplicates.isEmpty()) {
			problems.add(String.format("There are several repeated Test Cases in the System %s:%s",
					system.getName(), duplicates));
		}
		addOrphanResources(system, problems);
		addUnfulfilledTestCases(system, problems);
		return problems;
	}

	private static Set<String> findDuplicates(List<TestCase> testCases) {
		Set<String> seen = new HashSet<>();
		Set<String> duplicates = new LinkedHashSet<>();
		for (TestCase testCase : testCases) {
			if (!seen.add(testCase.getName())) {
				duplicates.add(testCase.getName());
			}
		}
		return duplicates;
	}

	private static void addOrphanResources(SystemUnderTest system, List<String> problems) {
		Set<String> requiredIds = system.getTestCases().stream()
				.map(TestCase::getAccessMode).filter(Objects::nonNull).flatMap(List::stream)
				.map(mode -> mode.getResource().getResourceID()).collect(Collectors.toSet());
		for (Resource resource : system.getResources()) {
			if (!requiredIds.contains(resource.getResourceID())) {
				problems.add(String.format("Resource %s not required by any test case", resource.getResourceID()));
			}
		}
	}

	private static void addUnfulfilledTestCases(SystemUnderTest system, List<String> problems) {
		for (TestCase testCase : system.getTestCases()) {
			if (testCase.getAccessMode() == null) {
				problems.add(String.format("The test case %s has no access mode list", testCase.getName()));
				continue;
			}
			List<Resource> required = testCase.getAccessMode().stream()
					.map(AccessMode::getResource).collect(Collectors.toList());
			if (!system.getResources().containsAll(required)) {
				problems.add(String.format("The test case  %s requires the resources: %s any of them "
						+ "doesn't exist in the system", testCase.getName(), required));
			}
		}
	}
}
