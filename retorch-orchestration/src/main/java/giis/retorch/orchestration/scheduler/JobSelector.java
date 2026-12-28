/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.model.TGroup;
import giis.retorch.orchestration.model.TJob;
import giis.retorch.orchestration.model.TestCase;

import java.util.ArrayList;
import java.util.List;

/** Assigns tests to candidate jobs in group order, preferring the later group on a cost tie. */
final class JobSelector {

	private static final String JOB_PREFIX = "TJobPriorSch";

	private JobSelector() {
	}

	static List<TJob> select(List<TGroup> groups) {
		List<TJob> jobs = new ArrayList<>();
		int index = 0;
		for (TGroup group : groups) {
			TJob candidate = new TJob(JOB_PREFIX + index++, 0, group.getTGroupResources());
			for (TestCase testCase : group.getTGroupTestCases()) {
				assignTest(testCase, candidate, jobs);
			}
			jobs.removeIf(job -> job.getListTestCases().isEmpty());
			if (!candidate.getListTestCases().isEmpty()) {
				jobs.add(candidate);
			}
		}
		return jobs;
	}

	private static void assignTest(TestCase testCase, TJob candidate, List<TJob> jobs) {
		for (TJob job : jobs) {
			if (job.getListTestCases().contains(testCase)) {
				if (job.getElasticityCostResources() >= candidate.getElasticityCostResources()) {
					job.removeTestCase(testCase);
					candidate.addTestCase(testCase);
				}
				return;
			}
		}
		candidate.addTestCase(testCase);
	}
}
