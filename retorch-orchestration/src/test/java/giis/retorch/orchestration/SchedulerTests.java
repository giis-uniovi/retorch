/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import ch.qos.logback.classic.Level;

import giis.retorch.orchestration.exception.NoTGroupsInTheSchedulerException;
import giis.retorch.orchestration.exception.NotValidSystemException;
import giis.retorch.orchestration.exception.SchedulingException;
import giis.retorch.orchestration.model.AccessMode;
import giis.retorch.orchestration.model.AccessModeTypes;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.ElasticityModel;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.SystemUnderTest;
import giis.retorch.orchestration.model.TGroup;
import giis.retorch.orchestration.model.TJob;
import giis.retorch.orchestration.model.TestCase;
import giis.retorch.orchestration.scheduler.RetorchAggregator;
import giis.retorch.orchestration.scheduler.RetorchScheduler;
import org.junit.Rule;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * {@code SchedulerTests} class provides the unitary tests of the different {@code RetorchScheduler} and
 * {@code RetorchAggregator} methods
 */
public class SchedulerTests {

    @Rule
    public final TestLog log = new TestLog(RetorchAggregator.class, RetorchScheduler.class);

    private final SchedulerUtils utils = new SchedulerUtils();

    private static Resource resource(String id) {
        Resource resource = new Resource(id);
        resource.setElasticityModel(new ElasticityModel(id, 1, 0));
        return resource;
    }

    private static TestCase testCase(String name, AccessMode... modes) {
        return new TestCase(name, SchedulerTests.class, Arrays.asList(modes));
    }

    private static AccessMode mode(AccessModeTypes.type type, Resource resource) {
        return new AccessMode(new AccessModeTypes(type.name()), false, 1, resource);
    }

    private static TGroup group(TestCase test, Resource... resources) {
        return new TGroup(Collections.singletonList(test), Arrays.asList(resources));
    }

    @Test
    public void testUnitArchIAggValidTGroup() throws Exception {
        RetorchAggregator aggregator = new RetorchAggregator(utils.generateSystemAggregator());
        List<TGroup> tGroups = aggregator.generateTGroups();
        assertEquals("the generation can be repeated", utils.getExpectedTGroups(), aggregator.generateTGroups());
        assertEquals("the first groups do not change", utils.getExpectedTGroups(), tGroups);
    }

    @Test
    public void testReplacementCombinationsAndEqualCostSelection() throws Exception {
        Resource a = resource("a");
        Resource b = resource("b");
        Resource c = resource("c");
        Resource d = resource("d");
        a.addReplaceableResource("c");
        b.addReplaceableResource("d");
        TestCase test = testCase("reader", mode(AccessModeTypes.type.READONLY, b), mode(AccessModeTypes.type.READONLY, a));
        List<Resource> resources = Arrays.asList(a, b, c, d);
        SystemUnderTest system = new SystemUnderTest("s", Collections.singletonList(test), Arrays.asList(a, b));
        RetorchAggregator aggregator = new RetorchAggregator(system, resources.stream()
                .collect(Collectors.toMap(Resource::getResourceID, resource -> resource)));
        List<TGroup> groups = aggregator.generateTGroups();
        assertEquals(Arrays.asList(group(test, a, b), group(test, a, d), group(test, c, b), group(test, c, d)), groups);
        List<Activity> selected = new RetorchScheduler(groups).generateActivities();
        assertEquals(1, selected.size());
        assertEquals(Arrays.asList(c, d), selected.get(0).getTJob().getListResourceClasses());

        a.addReplaceableResource("c");
        List<TGroup> repeated = aggregator.generateTGroups();
        assertEquals(4, repeated.size());
        assertEquals(Arrays.asList(test, test), repeated.get(2).getTGroupTestCases());
        assertEquals(Collections.singletonList(group(test)),
                new RetorchAggregator(system, Collections.emptyMap()).generateTGroups());
    }

    @Test
    public void testResourcesThatAreNotConfiguredAreLeftOut() throws Exception {
        Resource configured = resource("configured");
        Resource unknown = resource("unknown");
        TestCase writer = testCase("t1", mode(AccessModeTypes.type.WRITEONLY, configured),
                mode(AccessModeTypes.type.READONLY, unknown));
        TestCase reader = testCase("t2", mode(AccessModeTypes.type.READONLY, configured));
        SystemUnderTest system = new SystemUnderTest("s", Arrays.asList(writer, reader), Arrays.asList(configured, unknown));

        List<TGroup> tGroups = new RetorchAggregator(system, Collections.singletonMap("configured", configured))
                .generateTGroups();
        assertEquals("tests that write and tests that read are not grouped",
                Arrays.asList(group(writer, configured), group(reader, configured)), tGroups);
        assertEquals(Collections.singletonList("The resource with id unknown is not configured"), log.messages(Level.ERROR));
    }

    /** The strict mode fails with every problem and the lenient one logs them and continues without the system. */
    private void assertInvalidSystem(SystemUnderTest system, String... problems) throws Exception {
        NotValidSystemException error = assertThrows(NotValidSystemException.class, () -> new RetorchAggregator(system));
        assertEquals(Arrays.asList(problems), error.getProblems());
        int logged = log.messages(Level.ERROR).size();
        assertTrue(new RetorchAggregator(system, null, true).generateTGroups().isEmpty());
        List<String> messages = log.messages(Level.ERROR);
        assertEquals(Arrays.asList(problems), messages.subList(logged, messages.size()));
    }

    @Test
    public void testUnitArchAggInvalidSystemsListEveryProblem() throws Exception {
        assertInvalidSystem(new SystemUnderTest("EmptySystem"),
                "The number of resources in the system EmptySystem is zero",
                "The number of test cases in the system EmptySystem is zero");

        assertInvalidSystem(new SystemUnderTest("s", Collections.singletonList(new TestCase("t", getClass(), null)),
                        Collections.singletonList(resource("orphan"))),
                "Resource orphan not required by any test case",
                "The test case t has no access mode list");

        assertInvalidSystem(utils.getInvalidSystemAggregator(),
                "There are several repeated Test Cases in the System InvalidSystem:[tSevenAgg]",
                "The test case  TCNoRequired requires the resources: [res{InventedResourceID', p=[elasticParent], r=[lightInElasticResource], elas{'elasModelLightElasticResource', e=35, cost=15.0}, LOGICAL,[{name:memory, quantity:1.0}, {name:processor, quantity:0.5}]}] any of them doesn't exist in the system");
    }

    @Test
    public void testActivitiesAreSortedByTestNamesAndResources() throws Exception {
        Resource a = resource("a");
        Resource b = resource("b");
        List<Activity> activities = new RetorchScheduler(Arrays.asList(
                group(testCase("test1", mode(AccessModeTypes.type.READONLY, b)), b),
                group(testCase("test1", mode(AccessModeTypes.type.READONLY, a)), a),
                group(testCase("test10")))).generateActivities();

        List<String> described = new ArrayList<>();
        for (Activity activity : activities) {
            TJob tJob = activity.getTJob();
            described.add(tJob.getIdTJob() + " " + tJob.getListTestCases().get(0).getName() + " "
                    + tJob.getListResourceClasses().stream().map(Resource::getResourceID).collect(Collectors.toList()));
        }
        assertEquals("the ids follow the groups until the plan numbers the TJobs", Arrays.asList(
                "TJobPriorSch2 test10 []", "TJobPriorSch1 test1 [a]", "TJobPriorSch0 test1 [b]"), described);
    }

    @Test
    public void testUnitArchSchTJobsThatCannotBePlaced() throws Exception {
        TGroup unplaceable = utils.getUnplaceableTGroup();
        TGroup valid = utils.getNoRepeatedExpectedTGroups().get(2);
        String problem = "The TJob with the test cases [tUnplaceable] cannot be placed: "
                + "its resources [noInstancesRes] are not all available";
        SchedulingException error = assertThrows(SchedulingException.class,
                () -> new RetorchScheduler(Arrays.asList(valid, unplaceable)).generateActivities());
        assertEquals(Collections.singletonList(problem), error.getProblems());

        assertEquals(1, new RetorchScheduler(Arrays.asList(valid, unplaceable), true).generateActivities().size());
        assertTrue(new RetorchScheduler(Collections.singletonList(unplaceable), true).generateActivities().isEmpty());
        assertEquals(Arrays.asList(problem, problem), log.messages(Level.WARN));
    }

    @Test
    public void testUnitArchSchValidTGroupRepeated() throws Exception {
        List<Activity> listActivities = new RetorchScheduler(utils.getExpectedSchedulerTGroups()).generateActivities();
        List<Activity> expectedActivities =
                utils.getExpectedActivities().stream().sorted(Comparator.comparing(Activity::toString)).collect(Collectors.toList());
        assertEquals(expectedActivities.toString(), listActivities.toString());
    }

    @Test
    public void testUnitArchSchValidTGroupNoRepeated() throws Exception {
        List<Activity> listActivities = new RetorchScheduler(utils.getNoRepeatedExpectedTGroups()).generateActivities();
        assertEquals(utils.getExpectedNonRepeatedActivities(), listActivities);
    }

    @Test
    public void testUnitArchSchInvalidTGroups() throws Exception {
        assertThrows(NoTGroupsInTheSchedulerException.class,
                () -> new RetorchScheduler(Collections.<TGroup>emptyList()));
        new RetorchScheduler(utils.getInvalidTGroups());
        assertEquals(Collections.singletonList("There are repeated resources in one of the providedTGroups"),
                log.messages(Level.ERROR));
    }
}
