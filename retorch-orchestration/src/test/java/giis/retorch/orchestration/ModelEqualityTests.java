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
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Value based equality of the model: reflexive, symmetric, hash consistent and usable in hash collections.
 */
public class ModelEqualityTests {

    private Resource resource(String id, String... replaceable) {
        Resource res = new Resource(id);
        res.setElasticityModel(new ElasticityModel("em", 2, 1.5));
        for (String rep : replaceable) res.addReplaceableResource(rep);
        return res;
    }

    private TestCase testCase(String name, Resource res) {
        return new TestCase(name, ModelEqualityTests.class,
                new LinkedList<>(Collections.singletonList(
                        new AccessMode(new AccessModeTypes("READONLY"), true, 3, res))));
    }

    private void assertEqualAndSameHash(Object one, Object other) {
        assertTrue(one.equals(one));
        assertTrue(one.equals(other));
        assertTrue(other.equals(one));
        assertEquals(one.hashCode(), other.hashCode());
        Set<Object> set = new HashSet<>();
        set.add(one);
        assertTrue(set.contains(other));
        set.add(other);
        assertEquals(1, set.size());
    }

    @Test
    public void testResourceEqualsAndHash() {
        assertEqualAndSameHash(resource("r1", "b", "a"), resource("r1", "a", "b"));
        assertNotEquals(resource("r1"), resource("r2"));
        assertNotEquals(resource("r1", "a"), resource("r1"));
        assertEqualAndSameHash(resource("r1", "a", "a"), resource("r1", "a"));
        assertNotEquals(resource("r1", "a", "a"), resource("r1", "a", "b"));
        assertNotEquals(resource("r1", "a", "b"), resource("r1", "a", "a"));
    }

    @Test
    public void testElasticityCostEqualityForSpecialDoubleValues() {
        assertEqualAndSameHash(new ElasticityModel("em", 1, 0.0), new ElasticityModel("em", 1, -0.0));
        assertEqualAndSameHash(new ElasticityModel("em", 1, Double.NaN), new ElasticityModel("em", 1, Double.NaN));
    }

    @Test
    public void testEntitiesCopyTheirInputLists() {
        Resource first = resource("a");
        Resource second = resource("b");
        TestCase firstTest = testCase("a", first);
        TestCase secondTest = testCase("b", second);
        List<Resource> resources = new ArrayList<>(Arrays.asList(second, first));
        List<TestCase> tests = new ArrayList<>(Arrays.asList(secondTest, firstTest));
        List<AccessMode> modes = new ArrayList<>(firstTest.getAccessMode());
        List<Activity> predecessors = new ArrayList<>(Collections.singletonList(new Activity(new TJob())));

        SystemUnderTest system = new SystemUnderTest("system", tests, resources);
        assertEquals(Arrays.asList(second, first), resources);
        assertEquals(Arrays.asList(secondTest, firstTest), tests);
        TGroup group = new TGroup(tests, resources);
        assertEquals(Arrays.asList(secondTest, firstTest), tests);
        TJob job = new TJob("job", 0, resources);
        TestCase test = new TestCase("test", ModelEqualityTests.class, modes);
        Activity activity = new Activity(job, predecessors);

        resources.clear();
        tests.clear();
        modes.clear();
        predecessors.clear();
        assertEquals(Arrays.asList(first, second), system.getResources());
        assertEquals(Arrays.asList(firstTest, secondTest), system.getTestCases());
        assertEquals(Arrays.asList(second, first), group.getTGroupResources());
        assertEquals(Arrays.asList(firstTest, secondTest), group.getTGroupTestCases());
        assertEquals(Arrays.asList(second, first), job.getListResourceClasses());
        assertEquals(firstTest.getAccessMode(), test.getAccessMode());
        assertEquals(1, activity.getListPredecessors().size());

        test.setAccessMode(Collections.singletonList(firstTest.getAccessMode().get(0)));
        test.getAccessMode().clear();
        assertTrue(test.getAccessMode().isEmpty());
    }

    @Test
    public void testResourceCopiesCapacityAndHierarchyLists() {
        List<Capacity> capacities = new ArrayList<>(Arrays.asList(new Capacity("storage", 1),
                new Capacity("memory", 1)));
        List<String> hierarchy = new ArrayList<>(Collections.singletonList("parent"));
        Resource original = new Resource("r1", hierarchy, null, null, Resource.type.LOGICAL, capacities, "image");
        Resource copy = new Resource(original);
        capacities.clear();
        hierarchy.clear();
        assertEquals("memory", original.getMinimalCapacities().get(0).getName());
        assertEquals(Collections.singletonList("parent"), original.getHierarchyParent());
        original.getMinimalCapacities().clear();
        assertEquals(2, copy.getMinimalCapacities().size());
        assertTrue(new Resource().getMinimalCapacities().isEmpty());
        assertTrue(new Resource("r2").getMinimalCapacities().isEmpty());
    }

    @Test
    public void testResourceGettersDoNotMutate() {
        List<String> given = new ArrayList<>(Arrays.asList("b", "a"));
        Resource res = new Resource("r1");
        res.setReplaceable(given);
        assertEquals(Arrays.asList("a", "b"), res.getReplaceable());
        assertEquals(Arrays.asList("b", "a"), given);
        List<Capacity> capacities = new ArrayList<>(Arrays.asList(new Capacity("memory", 1), new Capacity("any", 1)));
        res.setMinimalCapacities(capacities);
        assertEquals("memory", capacities.get(0).getName());
    }

    @Test
    public void testAccessModeAndTestCase() {
        assertEqualAndSameHash(testCase("t1", resource("r1")), testCase("t1", resource("r1")));
        assertNotEquals(testCase("t1", resource("r1")), testCase("t2", resource("r1")));
        assertNotEquals(testCase("t1", resource("r1")), testCase("t1", resource("r2")));
        assertEqualAndSameHash(new AccessModeTypes("READONLY"), new AccessModeTypes("READONLY"));
    }

    @Test
    public void testTGroupIsSymmetric() {
        TGroup small = new TGroup(new LinkedList<>(Collections.singletonList(testCase("t1", resource("r1")))),
                new LinkedList<>(Collections.singletonList(resource("r1"))));
        TGroup big = new TGroup(new LinkedList<>(Arrays.asList(testCase("t1", resource("r1")),
                testCase("t2", resource("r1")))), new LinkedList<>(Collections.singletonList(resource("r1"))));
        assertFalse(small.equals(big));
        assertFalse(big.equals(small));
        TGroup same = new TGroup(new LinkedList<>(Collections.singletonList(testCase("t1", resource("r1")))),
                new LinkedList<>(Collections.singletonList(resource("r1"))));
        assertEqualAndSameHash(small, same);
    }

    private TJob tJob(String... testNames) {
        Resource res = resource("r1");
        TJob job = new TJob("TJobA", 1, new LinkedList<Resource>());
        job.addResource(res);
        for (String name : testNames) job.addTestCase(testCase(name, res));
        return job;
    }

    @Test
    public void testScheduleOfATJobFollowsItsTestCases() {
        TestCase sequential = new TestCase("seq", ModelEqualityTests.class, new LinkedList<>(Collections.singletonList(
                new AccessMode(new AccessModeTypes("READWRITE"), false, 1, resource("r1")))));
        TestCase shared = testCase("shared", resource("r1"));
        TJob job = new TJob("job", 0, new LinkedList<Resource>());
        job.addTestCase(sequential);
        job.addTestCase(shared);
        assertEquals("SequentialScheduling", job.getIntraTJobSchedule());
        job.removeTestCase(sequential);
        assertEquals("ParallelScheduling", job.getIntraTJobSchedule());
        job.removeTestCase(shared);
        assertEquals("the previous value stays without test cases", "ParallelScheduling", job.getIntraTJobSchedule());
    }

    @Test
    public void testTJobAndActivityAreSymmetric() {
        TJob small = tJob("t1");
        TJob big = tJob("t1", "t2");
        assertFalse(small.equals(big));
        assertFalse(big.equals(small));
        assertEqualAndSameHash(tJob("t1", "t2"), tJob("t2", "t1"));
        Activity first = new Activity(small, new Activity(tJob("t9")));
        Activity second = new Activity(tJob("t1"), new Activity(tJob("t9")));
        assertEqualAndSameHash(first, second);
        assertFalse(first.equals(new Activity(tJob("t1"))));
        assertFalse(new Activity(tJob("t1")).equals(first));
    }

    @Test
    public void testBothSpellingsOfTheResourceIdAreRead() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        assertEquals("a", mapper.readValue("{\"resourceID\":\"a\"}", Resource.class).getResourceID());
        assertEquals("a", mapper.readValue("{\"resourceId\":\"a\"}", Resource.class).getResourceID());
    }

    @Test
    public void testEveryAccessModeNameIsParsed() {
        for (AccessModeTypes.type type : AccessModeTypes.type.values()) {
            AccessModeTypes mode = new AccessModeTypes(type.name());
            assertEquals(type, mode.getAccessModeType());
            assertTrue(AccessModeTypes.isValidAccessMode(type.name()));
        }
        AccessModeTypes unknown = new AccessModeTypes("READ");
        assertEquals(null, unknown.getAccessModeType());
        assertEquals("READ", unknown.toString());
        assertFalse(AccessModeTypes.isValidAccessMode("READ"));
    }
}
