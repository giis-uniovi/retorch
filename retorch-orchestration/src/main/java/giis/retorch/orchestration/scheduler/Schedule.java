/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TJob;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/** The chronological moments of the schedule, each with its jobs and remaining resources. */
class Schedule {

	private final List<ScheduleMoment> moments = new ArrayList<>();
	private final List<Resource> baseResources;

	Schedule(List<Resource> baseResources) {
		this.baseResources = baseResources;
	}

	List<ScheduleMoment> getMoments() {
		return moments;
	}

	/**
	 * Places the job in the first moment with its required resources.
	 * @return whether the job could be placed using the base resources
	 */
	boolean addTJob(TJob tJob) {
		if (!baseResources.containsAll(tJob.getListResourceClasses())) {
			return false;
		}
		for (ScheduleMoment moment : moments) {
			if (moment.addTJob(tJob)) {
				return true;
			}
		}
		ScheduleMoment newMoment = new ScheduleMoment(new LinkedList<>(baseResources));
		moments.add(newMoment);
		return newMoment.addTJob(tJob);
	}
}
