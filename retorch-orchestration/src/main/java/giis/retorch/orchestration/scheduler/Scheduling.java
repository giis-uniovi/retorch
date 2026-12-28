/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TJob;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/** Holds the jobs and remaining resources of each chronological schedule moment. */
public class Scheduling {

	private final Map<Integer, ScheduleStruct> listMoments = new HashMap<>();
	private final List<Resource> baseResources;

	public Scheduling(List<Resource> listResources) {
		this.baseResources = listResources;
	}

	public Map<Integer, ScheduleStruct> getListMoments() {
		return listMoments;
	}

	/**
	 * Places the job in the first moment with its required resources.
	 * @return whether the job could be placed using the base resources
	 */
	public boolean addTJob(TJob tJob) {
		if (!baseResources.containsAll(tJob.getListResourceClasses())) {
			return false;
		}
		int moment = 1;
		while (listMoments.containsKey(moment)) {
			if (listMoments.get(moment).addTJob(tJob)) {
				return true;
			}
			moment++;
		}
		ScheduleStruct newMoment = new ScheduleStruct(new LinkedList<>(baseResources));
		listMoments.put(moment, newMoment);
		return newMoment.addTJob(tJob);
	}
}
