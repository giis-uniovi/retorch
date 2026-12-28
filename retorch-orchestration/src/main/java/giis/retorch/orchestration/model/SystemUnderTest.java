/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.model;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;

/**
 * The {@code SystemUnderTest} class represents the whole RETORCH System composed by the Lists of {@code Resources} and {@code TestCase}
 */
public class SystemUnderTest {

    private static final Logger logSystemClass = LoggerFactory.getLogger(SystemUnderTest.class);
    private static final Comparator<TestCase> BY_TEST_NAME = Comparator.comparing(TestCase::getName);
    private static final Comparator<Resource> BY_RESOURCE_ID = Comparator.comparing(Resource::getResourceID);

    private final String name;
    private final List<Resource> resources;
    private final List<TestCase> testCases;

    public SystemUnderTest(String name) {
        this.name = name;
        this.testCases = new LinkedList<>();
        this.resources = new LinkedList<>();
    }

    public SystemUnderTest(String name, List<TestCase> testCases, List<Resource> resources) {
        this.name = name;
        this.testCases = new LinkedList<>(testCases);
        this.resources = new LinkedList<>(resources);
        this.testCases.sort(BY_TEST_NAME);
        this.resources.sort(BY_RESOURCE_ID);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, new HashSet<>(resources), new HashSet<>(testCases));
    }

    @Override
    public boolean equals(Object obj) {
        if ((obj == null)||(!obj.getClass().equals(this.getClass()))) return false;
        SystemUnderTest objectToCompare = ((SystemUnderTest) obj);
        if (!Objects.equals(objectToCompare.getName(), this.name)) return false;
        boolean containAllResources = new HashSet<>(objectToCompare.getResources()).equals(new HashSet<>(this.getResources()));
        boolean containsAllTestCases = new HashSet<>(objectToCompare.getTestCases()).equals(new HashSet<>(this.getTestCases()));
        return containAllResources && containsAllTestCases;
    }
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("System ID: ").append(getName()).append("\n");
        sb.append("Resources:\n");
        for (Resource res : getResources()){
            sb.append("\t").append(res).append("\n");
        }
        sb.append("TestCases:\n");
        for (TestCase tc : getTestCases()){
            sb.append("\t").append(tc).append("\n");
        }
        return sb.toString();
    }

    public String getName() {return name;}
    public List<Resource> getResources() {return resources;}
    public List<TestCase> getTestCases() {return testCases;}

    public void addTestCase(TestCase test) {
        this.testCases.add(test);
        this.testCases.sort(BY_TEST_NAME);
    }

    public void addListOfResources(List<Resource> listResources) {
        this.resources.addAll(listResources);
        this.resources.sort(BY_RESOURCE_ID);
    }

    public void addResourceClass(Resource resource) {
        if (!this.resources.contains(resource)) {
            this.resources.add(resource);
        } else logSystemClass.debug("The resource {} is contained in the system", resource.getResourceID());
        this.resources.sort(BY_RESOURCE_ID);
    }

    public void addListTestCases(List<TestCase> listTestCases) {
        this.testCases.addAll(listTestCases);
        this.testCases.sort(BY_TEST_NAME);
    }

}
