/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import ch.qos.logback.classic.Level;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.SystemUnderTest;
import giis.retorch.orchestration.model.TestCase;
import giis.retorch.orchestration.exception.SchedulingException;
import giis.retorch.orchestration.model.TGroup;
import giis.retorch.orchestration.model.TJob;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.scheduler.ScheduleStruct;
import giis.retorch.orchestration.scheduler.NoTGroupsInTheSchedulerException;
import giis.retorch.orchestration.scheduler.NotValidSystemException;
import giis.retorch.orchestration.scheduler.RetorchAggregator;
import giis.retorch.orchestration.scheduler.RetorchScheduler;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * {@code SchedulerTests} class provides the unitary tests of the different {@code RetorchScheduler} and
 * {@code RetorchAggregator} methods
 */
public class SchedulerTests {

    @Rule
    public final TestLog log = new TestLog(RetorchAggregator.class, RetorchScheduler.class);
    private RetorchAggregator aggregator;
    private RetorchScheduler scheduler;
    private SchedulerUtils utils;
    private SystemUnderTest baseSystem;

    @Before
    public void setUp() {
        utils = new SchedulerUtils();
    }

    @Test
    public void testUnitArchIAggValidTGroup() throws Exception {
        baseSystem = utils.generateSystemAggregator();
        aggregator = new RetorchAggregator(baseSystem);
        List<TGroup> tGroupsOutputAggregator = aggregator.generateTGroups();
        List<TGroup> expectedTGroups = utils.getExpectedTGroups();
        Assert.assertEquals(expectedTGroups, tGroupsOutputAggregator);
    }

    @Test
    public void testActivityOrderPreservesPrefixNames() throws Exception {
        TGroup first = new TGroup();
        first.addTestCase(new TestCase("test1", getClass()));
        TGroup second = new TGroup();
        second.addTestCase(new TestCase("test10", getClass()));
        List<Activity> activities = new RetorchScheduler(Arrays.asList(first, second)).generateActivities();
        List<String> names = activities.stream().map(a -> a.getTJob().getListTestCases().get(0).getName())
                .collect(Collectors.toList());
        assertEquals(Arrays.asList("test10", "test1"), names);
    }

    @Test
    public void testGenerateTGroupsCanBeRepeated() throws Exception {
        RetorchAggregator reusable = new RetorchAggregator(utils.generateSystemAggregator());
        List<TGroup> first = reusable.generateTGroups();
        String original = first.toString();
        List<TGroup> second = reusable.generateTGroups();
        assertEquals(original, first.toString());
        assertEquals(original, second.toString());
    }

    @Test
    public void testNullAccessModesAreReportedWithOtherValidationProblems() throws Exception {
        SystemUnderTest invalid = new SystemUnderTest("MissingAccess");
        invalid.getTestCases().add(new TestCase("MissingModes", getClass(), null));
        try {
            new RetorchAggregator(invalid);
            Assert.fail("the system is not valid");
        } catch (NotValidSystemException e) {
            assertEquals(Arrays.asList("The number of resources in the system MissingAccess is zero",
                    "The test case MissingModes has no access mode list"), e.getProblems());
        }
    }

    @Test
    public void testLenientSchedulerReturnsEmptyWhenNoJobsCanBePlaced() throws Exception {
        RetorchScheduler lenient = new RetorchScheduler(
                Collections.singletonList(utils.getUnplaceableTGroup()), true);
        assertTrue(lenient.generateActivities().isEmpty());
        List<String> warnings = log.messages(Level.WARN);
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("cannot be placed"));
    }

    @Test
    public void testUnitArchAggInvalidTGroup() throws Exception {
        baseSystem = utils.getInvalidSystemAggregator();
        aggregator = new RetorchAggregator(baseSystem, null, true);
        List<String> listMessages = log.messages(Level.ERROR);
        //Checks that all the resources provided are required by a test case and  that all test cases have the required resources in the system
        assertEquals("The test case  TCNoRequired requires the resources: [res{InventedResourceID', p=[elasticParent], r=[lightInElasticResource], elas{'elasModelLightElasticResource', e=35, cost=15.0}, LOGICAL,[{name:memory, quantity:1.0}, {name:processor, quantity:0.5}]}] any of them doesn't exist in the system", listMessages.get(1));
        //Checks a repeated resource (invalid)
        assertEquals("There are several repeated Test Cases in the System " +
                "InvalidSystem:[tSevenAgg]", listMessages.get(0));
    }

    @Test
    public void testUnitArchAggInvalidSystemFailsListingEveryProblem() throws Exception {
        try {
            new RetorchAggregator(utils.getInvalidSystemAggregator());
            org.junit.Assert.fail("the system is not valid");
        } catch (NotValidSystemException e) {
            assertEquals(2, e.getProblems().size());
            assertTrue(e.getProblems().get(0).startsWith("There are several repeated Test Cases in the System InvalidSystem"));
            assertTrue(e.getProblems().get(1).startsWith("The test case  TCNoRequired requires the resources"));
        }
    }

    @Test
    public void testUnitArchAggEmptySystemFails() throws Exception {
        try {
            new RetorchAggregator(new SystemUnderTest("EmptySystem"));
            org.junit.Assert.fail("the system is empty");
        } catch (NotValidSystemException e) {
            assertEquals(Arrays.asList("The number of resources in the system EmptySystem is zero",
                    "The number of test cases in the system EmptySystem is zero"), e.getProblems());
        }
    }

    @Test
    public void testUnitArchSchTJobThatCannotBePlacedFails() throws Exception {
        // the TGroup resource is not among the (elastic) base resources the scheduler computes: give it zero instances
        TGroup unplaceable = utils.getUnplaceableTGroup();
        try {
            new RetorchScheduler(Collections.singletonList(unplaceable)).generateActivities();
            org.junit.Assert.fail("the TJob cannot be placed");
        } catch (SchedulingException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("cannot be placed"));
        }
    }

    @Test
    public void testUnitArchSchLenientDropsTheTJobThatCannotBePlaced() throws Exception {
        TGroup unplaceable = utils.getUnplaceableTGroup();
        TGroup valid = utils.getNoRepeatedExpectedTGroups().get(2);
        List<Activity> activities = new RetorchScheduler(Arrays.asList(valid, unplaceable), true).generateActivities();
        assertEquals(1, activities.size());
    }

    @Test
    public void testUnitArchAggInvalidEmptyTGroups() throws Exception {
        baseSystem = utils.generateSystemAggregator();
        aggregator = new RetorchAggregator(new SystemUnderTest("EmptySystem"), null, true);
        List<String> listMessages = log.messages(Level.ERROR);
        assertEquals(2, listMessages.size());
        assertEquals("The number of resources in the system EmptySystem is zero", listMessages.get(0));
        assertEquals("The number of test cases in the system EmptySystem is zero", listMessages.get(1));
    }

    @Test
    public void testUnitArchSchValidTGroupRepeated() throws Exception {
        List<TGroup> initialTGroups = utils.getExpectedSchedulerTGroups();
        scheduler = new RetorchScheduler(initialTGroups);
        List<Activity> listActivities = scheduler.generateActivities();
        List<Activity> expectedActivities =
                utils.getExpectedActivities().stream().sorted(Comparator.comparing(Activity::toString)).collect(Collectors.toList());
        assertEquals(expectedActivities.toString(), listActivities.toString());
    }

    @Test
    public void testUnitArchSchValidTGroupNoRepeated() throws Exception {
        List<TGroup> initialTGroups = utils.getNoRepeatedExpectedTGroups();
        scheduler = new RetorchScheduler(initialTGroups);
        List<Activity> listActivities = scheduler.generateActivities();
        List<Activity> expectedActivities = utils.getExpectedNonRepeatedActivities();
        assertEquals(expectedActivities, listActivities);
    }

    @Test(expected = NoTGroupsInTheSchedulerException.class)
    public void testUnitArchSchInvalidEmptyTGroup() throws Exception {
        scheduler = new RetorchScheduler(new LinkedList<>());
        scheduler.generateActivities();
    }

    @Test
    public void testUnitArchSchInvalidDuplicatedResources() throws Exception {
        List<TGroup> initialTGroups = utils.getInvalidTGroups();
        scheduler = new RetorchScheduler(initialTGroups);
        List<String> listMessages = log.messages(Level.ERROR);
        Assert.assertEquals("There are repeated resources in one of the providedTGroups", listMessages.get(0));
    }

    @Test
    public void testScheduleStructConsumesOneInstancePerResource() {
        Resource a = new Resource("a");
        Resource b = new Resource("b");
        ScheduleStruct moment = new ScheduleStruct(new LinkedList<>(Arrays.asList(a, a, b)));
        assertTrue(moment.addTJob(new TJob("one", 0, Collections.singletonList(a))));
        assertEquals(Arrays.asList(a, b), moment.getResourcesAvailable());
        assertTrue(moment.addTJob(new TJob("two", 0, Arrays.asList(a, b))));
        assertTrue(moment.getResourcesAvailable().isEmpty());
        assertFalse(moment.addTJob(new TJob("three", 0, Collections.singletonList(a))));
    }
}
