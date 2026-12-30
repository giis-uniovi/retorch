/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.exception.NotValidSystemException;
import giis.retorch.orchestration.classifier.ResourceSerializer;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.SystemUnderTest;
import giis.retorch.orchestration.model.TGroup;
import giis.retorch.orchestration.model.TestCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.Marker;
import org.slf4j.MarkerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Aggregates tests into groups that use compatible sets of resources. */
public class RetorchAggregator {

	private static final Logger LOG = LoggerFactory.getLogger(RetorchAggregator.class);
	private static final Marker ERROR_MARKER = MarkerFactory.getMarker("ErrorMarker");

	private final SystemUnderTest system;
	private final Map<String, Resource> availableResources;

	public RetorchAggregator(SystemUnderTest system) throws NotValidSystemException, IOException {
		this(system, null, false);
	}

	/** Uses the provided resources by id, or reads them from JSON when they are null. */
	public RetorchAggregator(SystemUnderTest system, Map<String, Resource> resources)
			throws NotValidSystemException, IOException {
		this(system, resources, false);
	}

	/** Validates the system and uses an empty system in lenient mode if validation fails. */
	public RetorchAggregator(SystemUnderTest system, Map<String, Resource> resources, boolean lenient)
			throws NotValidSystemException, IOException {
		List<String> problems = SystemValidator.findProblems(system);
		problems.forEach(LOG::error);
		if (problems.isEmpty()) {
			this.system = system;
			this.availableResources = resources != null
					? resources : new ResourceSerializer().deserializeResources(system.getName());
		} else if (lenient) {
			this.system = new SystemUnderTest("EmptySystem ERROR");
			this.availableResources = Collections.emptyMap();
		} else {
			throw new NotValidSystemException("The system " + system.getName() + " is not valid", problems);
		}
	}

	/** Generates a fresh, sorted list of groups from the tests and their resource combinations. */
	public List<TGroup> generateTGroups() {
		Map<String, TGroup> groups = new HashMap<>();
		for (TestCase testCase : system.getTestCases()) {
			List<List<Resource>> options = TestGrouping.resourceOptions(testCase, availableResources,
					id -> LOG.error(ERROR_MARKER, "The resource with id {} is not configured", id));
			TestGrouping.addTest(testCase, groups, options);
		}

		List<TGroup> result = new ArrayList<>(groups.values());
		// The same group participates in many comparisons. Build its resource string just once.
		Map<TGroup, String> order = new IdentityHashMap<>(result.size());
		result.forEach(group -> order.put(group, TestGrouping.resourceOrder(group)));
		result.sort(Comparator.comparing((TGroup group) -> order.get(group)).thenComparing(TestGrouping::testOrder));
		return result;
	}
}
