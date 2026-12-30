/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.annotations.AccessMode;
import giis.retorch.annotations.AccessModes;
import giis.retorch.orchestration.classifier.RetorchClassifier;
import giis.retorch.orchestration.exception.EmptyInputException;
import giis.retorch.orchestration.exception.InvalidSystemException;
import giis.retorch.orchestration.model.ElasticityModel;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.SystemUnderTest;
import giis.retorch.orchestration.model.TestCase;
import giis.retorch.orchestration.testdata.SyntheticInvalidClassTests;
import giis.retorch.orchestration.testdata.synteticpackage.SyntheticClassTwoTests;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** Classification of test classes, classpath packages and their resource definitions. */
public class ClassifierTests {
    private static final String SYSTEM_NAME = "ClassifierUnitTests";

    private final RetorchClassifier classifier = new RetorchClassifier();

    /** One test case: the bridge method of call, which copies its annotations, and the helper are not tests. */
    private static class TestWithHelper implements Callable<String> {
        @Override
        @AccessMode(resID = "heavyInElasticResource", accessMode = "READWRITE", concurrency = 2, sharing = true)
        public String call() {
            return helper();
        }

        private String helper() {
            return "The classifier only inspects this method to verify that unannotated helpers are ignored.";
        }
    }

    private static class RepeatedModes {
        @AccessModes({})
        public String empty() {
            return "explicit empty container";
        }

        @AccessMode(resID = "heavyInElasticResource", accessMode = "READWRITE", concurrency = 2, sharing = true)
        @AccessMode(resID = "lightElasticResource", accessMode = "READONLY", concurrency = 1, sharing = false)
        public String repeated() {
            return "two modes";
        }
    }

    @Test
    public void testEmptyAndRepeatedAnnotations() throws Exception {
        InvalidSystemException error = assertThrows(InvalidSystemException.class,
                () -> classifier.getSystemFromClass(SYSTEM_NAME, RepeatedModes.class));
        assertEquals(Collections.singletonList("The test method empty has no access mode"), error.getProblems());

        SystemUnderTest system = classifier.lenient(true).getSystemFromClass(SYSTEM_NAME, RepeatedModes.class);
        assertEquals(Collections.singletonList("repeated"), testNames(system));
        assertEquals(Arrays.asList("heavyInElasticResource:READWRITE:2:true", "lightElasticResource:READONLY:1:false"),
                system.getTestCases().get(0).getAccessMode().stream()
                        .map(mode -> mode.getResource().getResourceID() + ":" + mode.getType().getAccessModeType()
                                + ":" + mode.getConcurrency() + ":" + mode.getSharing())
                        .collect(Collectors.toList()));
    }

    private static Resource resource(String id) {
        Resource resource = new Resource(id);
        resource.setElasticityModel(new ElasticityModel(id, 1, 0));
        return resource;
    }

    private static List<String> testNames(SystemUnderTest system) {
        return system.getTestCases().stream().map(TestCase::getName).collect(Collectors.toList());
    }

    @Test
    public void testUnitArchIResValidPackage() throws Exception {
        String packageName = "giis.retorch.orchestration.testdata.synteticpackage";
        SystemUnderTest currentSystem = classifier.getSystemFromPackage(SYSTEM_NAME, packageName);
        assertEquals(new ClassifierUtils().generateSystemPackage().toString(), currentSystem.toString());
        assertEquals("testEightH", SyntheticClassTwoTests.class, currentSystem.getTestCases().get(0).getTestClass());
    }

    @Test
    public void testNothingToClassifyFails() {
        assertThrows(EmptyInputException.class,
                () -> classifier.getSystemFromPackage(SYSTEM_NAME, "retorch.examples.emptypackage"));
        assertThrows(EmptyInputException.class, () -> classifier.getSystemFromClass(SYSTEM_NAME, Runnable[].class));
    }

    @Test
    public void testUnitArchIResInvalidClass() throws Exception {
        InvalidSystemException error = assertThrows(InvalidSystemException.class,
                () -> classifier.getSystemFromClass(SYSTEM_NAME, SyntheticInvalidClassTests.class));
        assertEquals(Arrays.asList(
                "The resource heavyInvalidInElasRest is not tagged",
                "The resource ResourceNotExist is not tagged",
                "The resource OtherHeavyInElasRest is not tagged",
                "The AccessModeType in method testThreeAttributesLoosingAccessMode is not specified",
                "The Concurrency Attribute in method testTwoAttributesLoosingAccessMode is not present",
                "The ResourceID Attribute in method testTwoAttributesLoosingAccessMode is not present",
                "Invalid Concurrency in method validationAccessModeAttributes: non-shareable resource with concurrency > 1",
                "Invalid Concurrency in method validationAccessModeAttributes: shareable resource with concurrency < 2",
                "The AccessModeType in method validationAccessModeAttributes doesn't exist"),
                error.getProblems().stream().filter(problem -> !problem.endsWith("has no access mode"))
                        .collect(Collectors.toList()));

        // the lenient mode leaves out what is not valid
        SystemUnderTest partial = classifier.lenient(true).getSystemFromClass(SYSTEM_NAME, SyntheticInvalidClassTests.class);
        assertEquals(Collections.singletonList("resourceThatExistButNotAnnotated"), testNames(partial));
    }

    @Test
    public void testInvalidResourcesAreListed() throws Exception {
        Resource undefined = resource("undefined");
        undefined.addHierarchyParent("None");
        undefined.addReplaceableResource("None");
        undefined.setElasticityModel(new ElasticityModel("None", -1, -1));
        Resource unnamed = resource("None");
        unnamed.setHierarchyParent(null);
        unnamed.setElasticityModel(null);
        Resource incomplete = resource("incomplete");
        incomplete.setElasticityModel(new ElasticityModel(" ", -1, 1));
        Resource free = resource("free");
        free.setElasticityModel(new ElasticityModel("em", 1, -1));
        Resource wrong = resource("wrong");
        wrong.setHierarchyParent(Arrays.asList("parent1", "parent2"));
        wrong.setElasticityModel(new ElasticityModel("em", 0, -2));
        Map<String, Resource> resources = new LinkedHashMap<>();
        for (Resource resource : Arrays.asList(undefined, unnamed, incomplete, free, wrong)) {
            resources.put(resource.getResourceID(), resource);
        }
        resources.put("missing", null);
        resources.put("heavyInElasticResource", resource("heavyInElasticResource"));
        RetorchClassifier reader = new RetorchClassifier(resources);

        InvalidSystemException error = assertThrows(InvalidSystemException.class,
                () -> reader.getSystemFromClass(SYSTEM_NAME, TestWithHelper.class));
        assertEquals(Arrays.asList(
                "The Hierarchy Parent Attribute in resource undefined is not present",
                "The Replaceable Attribute in resource undefined is not present",
                "No Elasticity Annotation Specified in the resource undefined",
                "The Hierarchy Parent Attribute in resource None is not present",
                "The ResourceID Attribute in the res:None  is not present",
                "No Elasticity Annotation Specified in the resource None",
                "The ElasticityId Attribute in the resource incomplete  is not present",
                "The Elasticity Attribute in the resource incomplete is not present",
                "The Elasticity Cost Attribute in resource  free is not present",
                "Resource wrong has more than one hierarchy parent",
                "The Specified Elasticity  in resource wrong is not valid",
                "The Specified Elasticity Cost in resource wrong is not valid",
                "A resource definition is missing"), error.getProblems());

        SystemUnderTest partial = reader.lenient(true).getSystemFromClass(SYSTEM_NAME, TestWithHelper.class);
        assertEquals(Collections.singletonList(resource("heavyInElasticResource")), partial.getResources());
        assertEquals(Collections.singletonList("call"), testNames(partial));
    }

    @Test
    public void testInvalidReplacementChainCannotLeaveDanglingAccessModes() throws Exception {
        Resource primary = resource("heavyInElasticResource");
        Resource replacement = resource("replacement");
        primary.addReplaceableResource("replacement");
        replacement.addReplaceableResource("missing");
        Map<String, Resource> resources = new LinkedHashMap<>();
        resources.put(primary.getResourceID(), primary);
        resources.put(replacement.getResourceID(), replacement);
        RetorchClassifier reader = new RetorchClassifier(resources);

        InvalidSystemException error = assertThrows(InvalidSystemException.class,
                () -> reader.getSystemFromClass(SYSTEM_NAME, TestWithHelper.class));
        assertEquals(Arrays.asList("The Replaceable of resource replacement doesn't exist",
                "The Replaceable of resource heavyInElasticResource doesn't exist",
                "The resource heavyInElasticResource is not tagged",
                "The test method call has no access mode"), error.getProblems());
        assertTrue(error.getMessage(), error.getMessage().startsWith("The annotated tests of the system "
                + "ClassifierUnitTests are not valid (4 problems):\n  - The Replaceable of resource replacement "));
        SystemUnderTest partial = reader.lenient(true).getSystemFromClass(SYSTEM_NAME, TestWithHelper.class);
        assertTrue(partial.getResources().isEmpty());
        assertTrue(partial.getTestCases().isEmpty());

        resources.put("missing", resource("missing"));
        SystemUnderTest complete = reader.lenient(false).getSystemFromClass(SYSTEM_NAME, TestWithHelper.class);
        assertEquals(3, complete.getResources().size());
        assertEquals(Collections.singletonList("call"), testNames(complete));
    }
}
