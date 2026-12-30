/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TJob;

import java.util.LinkedList;
import java.util.List;

/** One moment of the schedule: the TJobs that run in it and the resources still available. */
class ScheduleMoment {

    private final List<Resource> resourcesAvailable;//Resources available
    private final List<TJob> listTJobs; //List with all the TJobs contained

    ScheduleMoment(List<Resource> listResources) {
        this.resourcesAvailable = listResources;
        this.listTJobs = new LinkedList<>();
    }

    List<Resource> getResourcesAvailable() {
        return resourcesAvailable;
    }
    List<TJob> getListTJobs() {
        return listTJobs;
    }

    boolean addTJob(TJob tJob) {
        List<Resource> resourcesRequiredByTJob = tJob.getListResourceClasses();
        if (resourcesAvailable.containsAll(resourcesRequiredByTJob)) {
            resourcesRequiredByTJob.forEach(resourcesAvailable::remove);
            listTJobs.add(tJob);
            return true;
        } else {
            return false;
        }
    }
}
