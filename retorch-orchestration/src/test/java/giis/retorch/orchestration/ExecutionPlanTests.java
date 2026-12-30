/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import com.fasterxml.jackson.databind.ObjectMapper;
import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.exception.EmptyInputException;
import giis.retorch.orchestration.exception.InvalidPlanException;
import giis.retorch.orchestration.model.AccessMode;
import giis.retorch.orchestration.model.AccessModeTypes;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.ElasticityModel;
import giis.retorch.orchestration.model.ExecutionPlan;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TJob;
import giis.retorch.orchestration.model.TestCase;
import giis.retorch.orchestration.orchestrator.ExecutionPlanWriter;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

/**
 * Validation, stages and numbering of the {@code ExecutionPlan}.
 */
public class ExecutionPlanTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void testGeneratedPlanMatchesTheProfilerContract() throws Exception {
        Resource executor = new Resource("executor");
        TJob login = new TJob("login", 0, Collections.singletonList(executor));
        login.addTestCase(new TestCase("loginOk", getClass()));
        login.addTestCase(new TestCase("loginKo", getClass()));
        TJob cart = new TJob("cart", 0, Arrays.asList(executor, new Resource("browser")));
        cart.addTestCase(new TestCase("addItem", getClass()));
        Activity first = new Activity(login);
        ExecutionPlan plan = ExecutionPlan.fromActivities(Arrays.asList(first, new Activity(cart, first),
                new Activity(new TJob(), first)));
        RetorchPaths paths = new RetorchPaths(tmp.getRoot().toPath());
        new ExecutionPlanWriter(paths).write(plan.getSortedActivities());

        ObjectMapper mapper = new ObjectMapper();
        assertEquals(mapper.readTree(GenericUtils.CONTRACT.resolve("executionplan.json").toFile()),
                mapper.readTree(paths.executionPlanFile().toFile()));
    }

    private Activity activity(String testName) {
        Resource resource = new Resource("res");
        resource.setElasticityModel(new ElasticityModel("em", 1, 1));
        TJob tJob = new TJob("Default", 0, new LinkedList<>(Collections.singletonList(resource)));
        if (testName != null) {
            tJob.addTestCase(new TestCase(testName, ExecutionPlanTests.class, new LinkedList<>(Collections.singletonList(
                    new AccessMode(new AccessModeTypes("READONLY"), false, 1, resource)))));
        }
        return new Activity(tJob);
    }

    private Activity after(Activity predecessor, String testName) {
        Activity activity = activity(testName);
        activity.addPredecessor(predecessor);
        return activity;
    }

    @Test
    public void testStagesAndNumbering() throws Exception {
        Activity first = activity("t1");
        Activity second = after(first, "t2");
        Activity third = after(first, "t3");
        Activity gateway = activity(null);
        gateway.addPredecessor(second);
        gateway.addPredecessor(third);
        Activity last = after(gateway, "t4");
        // not in dependency order on purpose
        ExecutionPlan plan = ExecutionPlan.fromActivities(Arrays.asList(last, gateway, third, second, first));

        assertEquals(Collections.singletonList(first), plan.getSortedActivities().get(0));
        assertEquals(Arrays.asList(third, second), plan.getSortedActivities().get(1));
        assertEquals(Collections.singletonList(gateway), plan.getSortedActivities().get(2));
        assertEquals(Collections.singletonList(last), plan.getSortedActivities().get(3));
        assertEquals("TJobA", first.getTJob().getIdTJob());
        assertEquals("TJobB", third.getTJob().getIdTJob());
        assertEquals("TJobC", second.getTJob().getIdTJob());
        assertEquals("GatewayActivity", gateway.getTJob().getIdTJob());
        assertEquals("TJobD", last.getTJob().getIdTJob());
        assertEquals(3, last.getTJob().getStage());
        assertEquals(4, plan.getTJobs().size());
    }

    @Test
    public void testIdentifiersBeyondTwentySixTJobs() throws Exception {
        List<Activity> activities = new ArrayList<>();
        for (int i = 0; i < 28; i++) {
            activities.add(activity("t" + i));
        }
        ExecutionPlan.fromActivities(activities);
        assertEquals("TJobZ", activities.get(25).getTJob().getIdTJob());
        assertEquals("TJobAA", activities.get(26).getTJob().getIdTJob());
        assertEquals("TJobAB", activities.get(27).getTJob().getIdTJob());
    }

    private static void assertInvalid(String problem, Activity... activities) {
        InvalidPlanException error = assertThrows(problem, InvalidPlanException.class,
                () -> ExecutionPlan.fromActivities(Arrays.asList(activities)));
        assertEquals("The execution plan is not valid (1 problem):\n  - " + problem, error.getMessage());
    }

    @Test
    public void testInvalidPlansAreRejected() {
        assertThrows(EmptyInputException.class, () -> ExecutionPlan.fromActivities(null));
        assertThrows(EmptyInputException.class, () -> ExecutionPlan.fromActivities(new LinkedList<Activity>()));

        Activity start = activity("t0");
        Activity one = after(start, "t1");
        Activity gateway = after(one, null);
        one.addPredecessor(gateway);
        assertInvalid("The activities form a cycle or depend on one: the activity with the tests [t1], "
                + "the gateway activity of the resources [res]", start, one, gateway);

        Activity two = activity("t2");
        Activity three = after(two, "t3");
        two.addPredecessor(three);
        assertInvalid("There is no initial activity (every activity has predecessors)", two, three);

        // an activity equal to one of the plan is not part of it
        Activity outsider = activity("t0");
        assertEquals(start, outsider);
        assertInvalid("the activity with the tests [t1] has the predecessor the activity with the tests [t0] "
                + "that is not part of the plan", start, after(outsider, "t1"));
    }

    @Test
    public void testPlanProtectsItsStageListsAndKeepsActivityIdentity() throws Exception {
        Activity first = activity("t1");
        Activity equivalent = activity("t1");
        Activity dependent = after(equivalent, "t2");
        ExecutionPlan plan = ExecutionPlan.fromActivities(Arrays.asList(first, equivalent, dependent));

        plan.getSortedActivities().get(0).clear();
        plan.getSortedActivities().clear();
        assertSame(first, plan.getSortedActivities().get(0).get(0));
        assertSame(equivalent, plan.getSortedActivities().get(0).get(1));
        assertSame(dependent, plan.getSortedActivities().get(1).get(0));
        assertEquals("TJobA", first.getTJob().getIdTJob());
        assertEquals("TJobB", equivalent.getTJob().getIdTJob());
    }
}
