/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.model;

import giis.retorch.orchestration.classifier.EmptyInputException;
import giis.retorch.orchestration.exception.InvalidPlanException;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * The {@code ExecutionPlan} class represents the execution of a series of TJobs: a validated graph of
 * {@code Activity} (a TJob and the activities that must finish before it) grouped by stage. Build it with
 * {@link #fromActivities(String, List)}, which validates the graph and numbers its TJobs.
 */
public final class ExecutionPlan {

    private final String name;
    private final List<TJob> tJobs;
    private final Map<Integer, LinkedList<Activity>> sortedActivities;

    private ExecutionPlan(String name, List<TJob> tJobs, Map<Integer, LinkedList<Activity>> sortedActivities) {
        this.name = name;
        this.tJobs = tJobs;
        this.sortedActivities = sortedActivities;
    }

    /**
     * Validates the activities, groups them by stage (an activity is in the stage after the last of its predecessors)
     * and gives the TJobs their stage and identifier (see {@link PlanNumbering}).
     *
     * @throws EmptyInputException  if there are no activities
     * @throws InvalidPlanException if the graph is not valid: a predecessor that is not in the list, a cycle or no
     *                              activity without predecessors; the message lists every problem
     */
    public static ExecutionPlan fromActivities(String name, List<Activity> activities)
            throws EmptyInputException, InvalidPlanException {
        if (activities == null || activities.isEmpty()) {
            throw new EmptyInputException("The provided list of activities is empty");
        }
        Map<Integer, LinkedList<Activity>> sorted = ActivityGraphValidator.validateAndGroup(activities);
        List<TJob> tJobs = PlanNumbering.assign(sorted);
        return new ExecutionPlan(name, tJobs, sorted);
    }

    public String getName() {
        return name;
    }

    /** The TJobs that execute test cases (gateway activities excluded), in numbering order. */
    public List<TJob> getTJobs() {
        return Collections.unmodifiableList(tJobs);
    }

    /** A snapshot of the stage lists, retaining the original activity instances. */
    public Map<Integer, LinkedList<Activity>> getSortedActivities() {
        Map<Integer, LinkedList<Activity>> snapshot = new HashMap<>();
        sortedActivities.forEach((stage, activities) -> snapshot.put(stage, new LinkedList<>(activities)));
        return snapshot;
    }
}
