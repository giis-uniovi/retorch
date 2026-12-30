/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.exception.NoTGroupsInTheSchedulerException;
import giis.retorch.orchestration.exception.SchedulingException;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TGroup;
import giis.retorch.orchestration.model.TJob;
import giis.retorch.orchestration.model.TestCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Schedules test groups into ordered activities using the available resources. */
public class RetorchScheduler {

	private static final Logger LOG = LoggerFactory.getLogger(RetorchScheduler.class);

	private final List<TGroup> groups;
	private final boolean lenient;

	public RetorchScheduler(List<TGroup> inputTGroups) throws NoTGroupsInTheSchedulerException {
		this(inputTGroups, false);
	}

	/** Creates a scheduler that logs and skips jobs that cannot be placed in lenient mode. */
	public RetorchScheduler(List<TGroup> inputTGroups, boolean lenient) throws NoTGroupsInTheSchedulerException {
		validateTGroups(inputTGroups);
		this.groups = inputTGroups;
		this.lenient = lenient;
	}

	private void validateTGroups(List<TGroup> inputTGroups) throws NoTGroupsInTheSchedulerException {
		if (inputTGroups.isEmpty()) {
			throw new NoTGroupsInTheSchedulerException("The TGroups List provided is empty");
		}
		for (TGroup group : inputTGroups) {
			List<Resource> resources = group.getTGroupResources();
			if (resources.stream().map(Resource::getResourceID).distinct().count() != resources.size()) {
				LOG.error("There are repeated resources in one of the providedTGroups");
			}
		}
	}

	/** Selects jobs, places them in the schedule, and produces their activity graph. */
	public List<Activity> generateActivities() throws SchedulingException {
		List<TJob> selectedJobs = JobSelector.select(groups);
		Schedule schedule = new Schedule(elasticInstancesOf(selectedJobs));
		List<String> unplaced = new ArrayList<>();
		for (TJob job : selectedJobs) {
			if (!schedule.addTJob(job)) {
				unplaced.add(describeUnplacedJob(job));
			}
		}
		if (!unplaced.isEmpty() && !lenient) {
			throw new SchedulingException("The tests cannot be scheduled", unplaced);
		}
		unplaced.forEach(LOG::warn);
		return ActivityBuilder.build(schedule);
	}

	/** One entry per elastic instance of every resource the jobs use. */
	private static List<Resource> elasticInstancesOf(List<TJob> jobs) {
		Set<String> seenIds = new LinkedHashSet<>();
		List<Resource> resources = new LinkedList<>();
		for (TJob job : jobs) {
			for (Resource resource : job.getListResourceClasses()) {
				if (seenIds.add(resource.getResourceID())) {
					for (int i = 0; i < resource.getElasticityModel().getElasticity(); i++) {
						resources.add(resource);
					}
				}
			}
		}
		return resources;
	}

	private String describeUnplacedJob(TJob job) {
		List<String> tests = job.getListTestCases().stream().map(TestCase::getName).collect(Collectors.toList());
		List<String> resources = job.getListResourceClasses().stream().map(Resource::getResourceID)
				.collect(Collectors.toList());
		return String.format("The TJob with the test cases %s cannot be placed: its resources %s are not all available",
				tests, resources);
	}
}
