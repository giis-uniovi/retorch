/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import com.fasterxml.jackson.databind.ObjectMapper;

import giis.retorch.orchestration.model.AccessMode;
import giis.retorch.orchestration.model.AccessModeTypes;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.Capacity;
import giis.retorch.orchestration.model.ElasticityModel;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.SystemUnderTest;
import giis.retorch.orchestration.model.TGroup;
import giis.retorch.orchestration.model.TJob;
import giis.retorch.orchestration.model.TestCase;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Entities of the model: value based equality, defensive copies of their lists and derived values.
 */
public class ModelEqualityTests {

    private static final double DELTA = 0;

    private static Resource resource(String id, String... replaceable) {
        return new Resource(id, Collections.<String>emptyList(), Arrays.asList(replaceable),
                new ElasticityModel("em", 2, 1.5), Resource.type.LOGICAL, null, "image");
    }

    private static AccessMode mode(String type, boolean sharing, int concurrency, String resource) {
        return new AccessMode(new AccessModeTypes(type), sharing, concurrency, resource(resource));
    }

    /** A test case that shares the resource with two more. */
    private static TestCase testCase(String name, String resource) {
        return new TestCase(name, ModelEqualityTests.class,
                Collections.singletonList(mode("READONLY", true, 3, resource)));
    }

    private static TJob tJob(List<Resource> resources, TestCase... tests) {
        TJob job = new TJob("job", 0, resources);
        for (TestCase test : tests) job.addTestCase(test);
        return job;
    }

    /** Equal to the same value and different from null, other classes and every value that differs in one field. */
    private static void assertValue(Object value, Object same, Object... different) {
        String name = value.getClass().getSimpleName();
        assertTrue(name, value.equals(value));
        assertTrue(name, value.equals(same) && same.equals(value));
        assertEquals(name, value.hashCode(), same.hashCode());
        assertNotEquals("constant hash of " + name, value.hashCode(), different[0].hashCode());
        assertFalse(name, value.equals(null));
        assertFalse(name, value.equals(new Object()));
        for (Object other : different) {
            assertFalse(value + " - " + other, value.equals(other) || other.equals(value));
        }
    }

    @Test
    public void testEntitiesAreComparedByValue() {
        assertValue(new Capacity("memory", 1), new Capacity("memory", 1),
                new Capacity("slots", 1), new Capacity("memory", 2));

        assertValue(new ElasticityModel("em", 1, 2), new ElasticityModel("em", 1, 2),
                new ElasticityModel("other", 1, 2), new ElasticityModel("em", 2, 2), new ElasticityModel("em", 1, 3));
        assertValue(new ElasticityModel("em", 1, 0.0), new ElasticityModel("em", 1, -0.0),
                new ElasticityModel("em", 1, Double.NaN));
        assertValue(new ElasticityModel("em", 1, Double.NaN), new ElasticityModel("em", 1, Double.NaN),
                new ElasticityModel("em", 1, 0));

        // the order and the repetitions of the replaceable resources are not relevant
        Resource otherType = resource("r1", "a", "b");
        otherType.setResourceType(Resource.type.PHYSICAL);
        Resource otherModel = resource("r1", "a", "b");
        otherModel.setElasticityModel(new ElasticityModel("em2", 2, 1.5));
        Resource otherParent = resource("r1", "a", "b");
        otherParent.setHierarchyParent(Collections.singletonList("parent"));
        assertValue(resource("r1", "a", "b"), resource("r1", "b", "a", "a"),
                resource("r2", "a", "b"), resource("r1", "a"), otherType, otherModel, otherParent);

        assertValue(new AccessModeTypes("READONLY"), new AccessModeTypes("READONLY"), new AccessModeTypes("DYNAMIC"));
        assertValue(mode("READONLY", true, 3, "r1"), new AccessMode(mode("READONLY", true, 3, "r1")),
                mode("READWRITE", true, 3, "r1"), mode("READONLY", false, 3, "r1"), mode("READONLY", true, 4, "r1"),
                mode("READONLY", true, 3, "r2"));
        assertValue(testCase("t1", "r1"), testCase("t1", "r1"), testCase("t2", "r1"), testCase("t1", "r2"));
        assertValue(new TestCase("t1", null, null), new TestCase("t1", null), testCase("t1", "r1"));

        List<Resource> r1 = Collections.singletonList(resource("r1"));
        List<Resource> r1AndR2 = Arrays.asList(resource("r1"), resource("r2"));
        List<TestCase> t1 = Collections.singletonList(testCase("t1", "r1"));
        List<TestCase> t1AndT2 = Arrays.asList(testCase("t1", "r1"), testCase("t2", "r1"));
        assertValue(new SystemUnderTest("s", t1, r1), new SystemUnderTest("s", t1, r1),
                new SystemUnderTest("s2", t1, r1), new SystemUnderTest("s", t1AndT2, r1),
                new SystemUnderTest("s", t1, r1AndR2));
        assertValue(new TGroup(t1, r1), new TGroup(t1, r1), new TGroup(t1AndT2, r1), new TGroup(t1, r1AndR2));

        TestCase sequential = new TestCase("t1", null, Collections.singletonList(mode("READONLY", false, 1, "r1")));
        assertValue(tJob(r1, testCase("t1", "r1"), testCase("t2", "r1")),
                tJob(r1, testCase("t2", "r1"), testCase("t1", "r1")),
                tJob(r1, testCase("t1", "r1")), tJob(r1AndR2, testCase("t1", "r1"), testCase("t2", "r1")),
                tJob(r1, sequential));
        TJob first = tJob(r1, testCase("t1", "r1"));
        TJob second = tJob(r1, testCase("t2", "r1"));
        assertValue(new Activity(second, new Activity(first)), new Activity(second, new Activity(first)),
                new Activity(first, new Activity(first)), new Activity(second), new Activity(second, new Activity(second)));
    }

    @Test
    public void testEntitiesCopyAndSortTheirLists() {
        Resource a = resource("a");
        Resource b = resource("b");
        TestCase firstTest = testCase("a", "a");
        TestCase secondTest = testCase("b", "b");
        List<Resource> resources = new ArrayList<>(Arrays.asList(b, a));
        List<TestCase> tests = new ArrayList<>(Arrays.asList(secondTest, firstTest));
        List<AccessMode> modes = new ArrayList<>(firstTest.getAccessMode());
        List<Activity> predecessors = new ArrayList<>(Collections.singletonList(new Activity(new TJob())));

        SystemUnderTest system = new SystemUnderTest("system", tests, resources);
        TGroup group = new TGroup(tests, resources);
        TJob job = new TJob("job", 0, resources);
        TestCase test = new TestCase("test", ModelEqualityTests.class, modes);
        TestCase changedTest = new TestCase("test", ModelEqualityTests.class);
        changedTest.setAccessMode(modes);
        Activity activity = new Activity(job, predecessors);
        assertEquals("the given list is not sorted", Arrays.asList(b, a), resources);
        assertEquals("the given list is not sorted", Arrays.asList(secondTest, firstTest), tests);
        resources.clear();
        tests.clear();
        modes.clear();
        predecessors.clear();

        assertEquals(Arrays.asList(a, b), system.getResources());
        assertEquals(Arrays.asList(firstTest, secondTest), system.getTestCases());
        assertEquals(Arrays.asList(b, a), group.getTGroupResources());
        assertEquals(Arrays.asList(firstTest, secondTest), group.getTGroupTestCases());
        assertEquals(Arrays.asList(b, a), job.getListResourceClasses());
        assertEquals(firstTest.getAccessMode(), test.getAccessMode());
        assertEquals(firstTest.getAccessMode(), changedTest.getAccessMode());
        assertEquals(1, activity.getListPredecessors().size());

        // what is added later is sorted too
        SystemUnderTest filled = new SystemUnderTest("system");
        filled.addListTestCases(Arrays.asList(secondTest, firstTest));
        assertEquals(system.getTestCases(), filled.getTestCases());
        TGroup filledGroup = new TGroup();
        filledGroup.addTestCase(secondTest);
        filledGroup.addTestCase(firstTest);
        assertEquals(group.getTGroupTestCases(), filledGroup.getTGroupTestCases());

        TJob.getListTJobLifecyclesNames().clear();
        TJob.getListTJobLifecyclesWithDesiredOrder().clear();
        Capacity.getCapacityNames().clear();
        assertEquals(3, TJob.getListTJobLifecyclesNames().size());
        assertEquals(Arrays.asList("setup", "testexec", "teardown"), TJob.getListTJobLifecyclesWithDesiredOrder());
        assertEquals(4, Capacity.getCapacityNames().size());
    }

    @Test
    public void testResourceCopiesAndSortsItsLists() {
        List<Capacity> capacities = new ArrayList<>(Arrays.asList(new Capacity("storage", 1), new Capacity("memory", 1)));
        List<String> hierarchy = new ArrayList<>(Collections.singletonList("parent"));
        Resource original = new Resource("r1", hierarchy, null, null, Resource.type.LOGICAL, capacities, "image");
        Resource copy = new Resource(original);
        assertEquals("the given list is not sorted", "storage", capacities.get(0).getName());
        capacities.clear();
        hierarchy.clear();
        assertEquals("memory", original.getMinimalCapacities().get(0).getName());
        assertEquals(Collections.singletonList("parent"), original.getHierarchyParent());
        original.getMinimalCapacities().clear();
        original.addReplaceableResource("b");
        original.addReplaceableResource("a");
        assertEquals(Arrays.asList("a", "b"), original.getReplaceable());
        assertEquals(2, copy.getMinimalCapacities().size());
        assertTrue(copy.getReplaceable().isEmpty());

        List<String> replaceable = new ArrayList<>(Arrays.asList("b", "a"));
        Resource changed = new Resource("r2");
        assertTrue(changed.getMinimalCapacities().isEmpty());
        changed.setReplaceable(replaceable);
        changed.setMinimalCapacities(Arrays.asList(new Capacity("memory", 1), new Capacity("any", 1)));
        assertEquals(Arrays.asList("a", "b"), changed.getReplaceable());
        assertEquals("the given list is not sorted", Arrays.asList("b", "a"), replaceable);
        assertEquals("an unknown capacity is sorted by the name it receives", "Wrong Capacity",
                changed.getMinimalCapacities().get(0).getName());
    }

    @Test
    public void testTJobFollowsItsTestCasesAndResources() {
        TestCase sequential = new TestCase("seq", ModelEqualityTests.class,
                Collections.singletonList(mode("READWRITE", false, 1, "r1")));
        TestCase shared = testCase("shared", "r1");
        TJob job = new TJob("job", 0, Collections.<Resource>emptyList());
        assertTrue(job.addTestCase(shared));
        assertFalse("a test case is added once", job.addTestCase(testCase("shared", "r1")));
        assertEquals(Collections.singletonList(shared), job.getListTestCases());
        assertEquals("ParallelScheduling", job.getIntraTJobSchedule());
        job.addListTestCases(Collections.singletonList(sequential));
        assertEquals("SequentialScheduling", job.getIntraTJobSchedule());
        job.removeTestCase(sequential);
        assertEquals("ParallelScheduling", job.getIntraTJobSchedule());
        job.removeTestCase(shared);
        assertEquals("the previous value stays without test cases", "ParallelScheduling", job.getIntraTJobSchedule());

        assertTrue(job.addResource(resource("r1")));
        assertFalse("a resource is added once", job.addResource(resource("r1")));
        job.addListResources(Arrays.asList(resource("r1"), resource("r2")));
        assertEquals(Arrays.asList(resource("r1"), resource("r2")), job.getListResourceClasses());
        assertEquals("the cost of the two resources", 3, job.getElasticityCostResources(), DELTA);
    }

    @Test
    public void testSystemIsDescribedWithItsResourcesAndTestCases() {
        SystemUnderTest system = new SystemUnderTest("s", Collections.singletonList(testCase("t1", "r1")),
                Collections.singletonList(resource("r1", "r2")));
        assertEquals("System ID: s\nResources:\n\tres{r1', p=[], r=[r2], elas{'em', e=2, cost=1.5}, LOGICAL,[]}\n"
                + "TestCases:\n\ttc{'t1', [a.m.{READONLY, true, 3,'res{r1', p=[], r=[], "
                + "elas{'em', e=2, cost=1.5}, LOGICAL,[]}'}]}\n", system.toString());
    }

    @Test
    public void testResourceJsonAcceptsBothIdSpellingsAndNoCapacities() throws Exception {
        // the capacities are measured when the pipeline runs, so the resources file does not have to declare them
        for (String idField : Arrays.asList("resourceID", "resourceId")) {
            Resource read = new ObjectMapper().readValue("{\"" + idField + "\":\"a\"}", Resource.class);
            assertEquals("a", read.getResourceID());
            assertTrue(read.getMinimalCapacities().isEmpty());
        }
    }

    @Test
    public void testEveryAccessModeNameIsParsed() {
        for (AccessModeTypes.type type : AccessModeTypes.type.values()) {
            assertEquals(type, new AccessModeTypes(type.name()).getAccessModeType());
            assertTrue(AccessModeTypes.isValidAccessMode(type.name()));
        }
        AccessModeTypes unknown = new AccessModeTypes("READ");
        assertEquals(null, unknown.getAccessModeType());
        assertEquals("READ", unknown.toString());
        assertFalse(AccessModeTypes.isValidAccessMode("READ"));
    }
}
