/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import ch.qos.logback.classic.Level;
import giis.retorch.annotations.AccessMode;
import giis.retorch.orchestration.model.ElasticityModel;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.SystemUnderTest;
import giis.retorch.orchestration.model.TestCase;
import giis.retorch.orchestration.classifier.EmptyInputException;
import giis.retorch.orchestration.exception.InvalidSystemException;
import giis.retorch.orchestration.classifier.RetorchClassifier;
import giis.retorch.orchestration.testdata.SyntheticInvalidClassTests;
import giis.retorch.orchestration.testdata.synteticpackage.insidepackage.SyntheticClassOneTests;
import org.junit.Before;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;

/** Classification of test classes, classpath packages and their resource definitions. */
public class ClassifierTests {

    private static final String SYSTEM_NAME = "ClassifierUnitTests";
    @Rule
    public final TestLog log = new TestLog(RetorchClassifier.class);
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private RetorchClassifier classifier;
    private ClassifierUtils utilsClassifier;

    @Before
    public void setUp() {
        classifier = new RetorchClassifier();
        utilsClassifier = new ClassifierUtils();
    }

    @Test
    public void testUnitArchIResValidPackage() throws Exception {
        String packageName = "giis.retorch.orchestration.testdata.synteticpackage";
        SystemUnderTest currentSystem = classifier.getSystemFromPackage(SYSTEM_NAME, packageName);
        SystemUnderTest expectedSystem = utilsClassifier.generateSystemPackage();
        assertEquals(expectedSystem.toString(), currentSystem.toString());
    }

    @Test
    public void testUnitArchIResValidClass() throws Exception {
        Class<?> testClass = SyntheticClassOneTests.class;
        SystemUnderTest system = classifier.getSystemFromClass(SYSTEM_NAME, testClass);
        SystemUnderTest expectedSystem = utilsClassifier.generateSystemFromClass();
        assertEquals(expectedSystem.toString(), system.toString());
    }

    @Test(expected = EmptyInputException.class)
    public void testUnitArchIResInvalidEmptyPackage() throws Exception {
        String packageName = "retorch.examples.architecture.aggregator.emptypackage";
        classifier.getSystemFromPackage(SYSTEM_NAME, packageName);
    }

    @Test
    public void testUnitArchIResInvalidClassFailsListingEveryProblem() throws Exception {
        try {
            classifier.getSystemFromClass(SYSTEM_NAME, SyntheticInvalidClassTests.class);
            org.junit.Assert.fail("the annotations are invalid");
        } catch (InvalidSystemException e) {
            assertTrue(e.getProblems().size() > 1);
            assertTrue(e.getProblems().contains("The AccessModeType in method testThreeAttributesLoosingAccessMode is not specified"));
            assertTrue(e.getProblems().contains("The Concurrency Attribute in method testTwoAttributesLoosingAccessMode is not present"));
            assertTrue(e.getMessage().contains("validationAccessModeAttributes"));
        }
    }

    @Test
    public void testUnitArchIResMethodsWithoutRetorchAnnotationsAreNotTests() throws Exception {
        SystemUnderTest system = classifier.getSystemFromClass(SYSTEM_NAME, TestWithHelper.class);
        assertEquals(1, system.getTestCases().size());
        assertTrue(log.messages(Level.ERROR).isEmpty());
    }

    private static class TestWithHelper {
        @AccessMode(resID = "heavyInElasticResource", accessMode = "READWRITE", concurrency = 1)
        public void annotated() {
            helper();
        }

        private void helper() {
            // The classifier only inspects this method to verify that unannotated helpers are ignored.
        }
    }

    @Test
    public void testClassAndPackageReportBothResourceAndElasticityProblems() {
        Resource invalidResource = new Resource("invalid");
        invalidResource.addHierarchyParent("None");
        invalidResource.setElasticityModel(new ElasticityModel("None", -1, -1));
        RetorchClassifier invalidClassifier = new RetorchClassifier(
                Collections.singletonMap(invalidResource.getResourceID(), invalidResource));

        InvalidSystemException classError = assertThrows(InvalidSystemException.class,
                () -> invalidClassifier.getSystemFromClass(SYSTEM_NAME, SyntheticClassOneTests.class));
        InvalidSystemException packageError = assertThrows(InvalidSystemException.class,
                () -> invalidClassifier.getSystemFromPackage(SYSTEM_NAME, SYNTHETIC_PACKAGE));
        String elasticityProblem = "No Elasticity Annotation Specified in the resource invalid";
        String hierarchyProblem = "The Hierarchy Parent Attribute in resource invalid is not present";
        assertTrue(classError.getProblems().contains(elasticityProblem));
        assertTrue(classError.getProblems().contains(hierarchyProblem));
        assertTrue(packageError.getProblems().contains(elasticityProblem));
        assertTrue(packageError.getProblems().contains(hierarchyProblem));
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
        assertTrue(error.getProblems().contains("The Replaceable of resource replacement doesn't exist"));
        assertTrue(error.getProblems().contains("The Replaceable of resource heavyInElasticResource doesn't exist"));
        SystemUnderTest partial = reader.lenient(true).getSystemFromClass(SYSTEM_NAME, TestWithHelper.class);
        assertTrue(partial.getResources().isEmpty());
        assertTrue(partial.getTestCases().isEmpty());

        resources.put("missing", resource("missing"));
        SystemUnderTest complete = reader.lenient(false).getSystemFromClass(SYSTEM_NAME, TestWithHelper.class);
        assertEquals(3, complete.getResources().size());
        assertEquals(1, complete.getTestCases().size());
    }

    private static Resource resource(String id) {
        Resource resource = new Resource(id);
        resource.setElasticityModel(new ElasticityModel(id, 1, 0));
        return resource;
    }

    @Test
    public void testSingleMethodDiagnosticsDoNotLeakIntoClassification() throws Exception {
        Resource resource = resource("heavyInElasticResource");
        Map<String, Resource> resources = Collections.singletonMap(resource.getResourceID(), resource);
        RetorchClassifier reader = new RetorchClassifier(resources);
        assertFalse(reader.getRequiredResource("unknown", resources).isPresent());
        assertFalse(reader.validateTestCase(new TestCase("invalid", getClass(), null)));
        assertTrue(reader.validateTestCase(reader.getTestCasesFromMethod(
                TestWithHelper.class.getDeclaredMethod("annotated"), TestWithHelper.class, resources)));
        assertTrue(reader.getAccessModesFromMethod(TestWithHelper.class.getDeclaredMethod("helper"), resources).isEmpty());
        assertEquals(1, reader.getSystemFromClass(SYSTEM_NAME, TestWithHelper.class).getTestCases().size());
    }

    @Test
    public void testResourceDiagnosticsIncludeEveryInvalidField() {
        Resource invalid = resource("invalid");
        invalid.addHierarchyParent("parent1");
        invalid.addHierarchyParent("parent2");
        invalid.addReplaceableResource("None");
        invalid.setElasticityModel(new ElasticityModel("None", 0, -2));
        RetorchClassifier reader = new RetorchClassifier(Collections.singletonMap("invalid", invalid));
        InvalidSystemException error = assertThrows(InvalidSystemException.class,
                () -> reader.getSystemFromClass(SYSTEM_NAME, TestWithHelper.class));

        assertTrue(error.getMessage().contains("more than one hierarchy parent"));
        assertTrue(error.getMessage().contains("Replaceable Attribute"));
        assertTrue(error.getMessage().contains("ElasticityId Attribute"));
        assertTrue(error.getMessage().contains("Specified Elasticity "));
        assertTrue(error.getMessage().contains("Specified Elasticity Cost"));
    }

    @Test
    public void testUnitArchIResInvalidClass() throws Exception {
        Class<?> invalidClass = SyntheticInvalidClassTests.class;
        classifier.lenient(true).getSystemFromClass(SYSTEM_NAME, invalidClass);
        List<String> listMessages = log.messages(Level.ERROR);
        // Omission of attributes in the accessMode
        assertTrue(listMessages.contains("The AccessModeType in method testThreeAttributesLoosingAccessMode is not specified")); // Check that the omitted AccessMode is detected
        assertTrue(listMessages.contains("The Concurrency Attribute in method testTwoAttributesLoosingAccessMode is not present")); // Check that the concurrency omitted is detected
        assertTrue(listMessages.contains("The ResourceID Attribute in method testTwoAttributesLoosingAccessMode is not present")); // Check that the resourceId omitted is detected
        // Validation of the attributes
        assertTrue(listMessages.contains("The AccessModeType in method validationAccessModeAttributes doesn't exist")); // AccessMode Invalid
        assertTrue(listMessages.contains("Invalid Concurrency in method validationAccessModeAttributes: non-shareable resource with concurrency > 1")); // Concurrency Invalid sharing=true && <2 and sharing
        assertTrue(listMessages.contains("Invalid Concurrency in method validationAccessModeAttributes: shareable resource with concurrency < 2")); // Concurrency Invalid
    }

    private static final String SYNTHETIC_PACKAGE = "giis.retorch.orchestration.testdata.synteticpackage";

    private void addToJar(JarOutputStream out, File directory, String entryPrefix) throws IOException {
        File[] files = directory.listFiles();
        for (File file : files) {
            String name = entryPrefix + file.getName();
            if (file.isDirectory()) {
                out.putNextEntry(new JarEntry(name + "/"));
                out.closeEntry();
                addToJar(out, file, name + "/");
            } else {
                out.putNextEntry(new JarEntry(name));
                out.write(Files.readAllBytes(file.toPath()));
                out.closeEntry();
            }
        }
    }

    @Test
    public void testUnitArchIResValidPackageInsideAJar() throws Exception {
        File jar = tmp.newFile("tests.jar");
        String packagePath = SYNTHETIC_PACKAGE.replace('.', '/');
        try (JarOutputStream out = new JarOutputStream(new FileOutputStream(jar))) {
            StringBuilder entryPrefix = new StringBuilder();
            for (String folder : packagePath.split("/")) {
                entryPrefix.append(folder).append('/');
                out.putNextEntry(new JarEntry(entryPrefix.toString()));
                out.closeEntry();
            }
            addToJar(out, new File("target/test-classes/" + packagePath), entryPrefix.toString());
        }
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        // the parent hides the package, so the classes can only come from the jar
        ClassLoader hidingParent = new ClassLoader(original) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith(SYNTHETIC_PACKAGE)) {
                    throw new ClassNotFoundException(name);
                }
                return super.loadClass(name, resolve);
            }

            @Override
            public URL getResource(String name) {
                return name.startsWith(packagePath) ? null : super.getResource(name);
            }
        };
        try (URLClassLoader jarLoader = new URLClassLoader(new URL[] {jar.toURI().toURL()}, hidingParent)) {
            Thread.currentThread().setContextClassLoader(jarLoader);
            SystemUnderTest currentSystem = classifier.getSystemFromPackage(SYSTEM_NAME, SYNTHETIC_PACKAGE);
            assertEquals(utilsClassifier.generateSystemPackage().toString(), currentSystem.toString());
            assertTrue(currentSystem.getTestCases().get(0).getTestClass().getClassLoader() == jarLoader);
        } finally {
            Thread.currentThread().setContextClassLoader(original);
        }
    }

    @Test(expected = EmptyInputException.class)
    public void testUnitArchIResUnknownPackageFails() throws Exception {
        classifier.getSystemFromPackage(SYSTEM_NAME, SYNTHETIC_PACKAGE + ".doesnotexist");
    }
}
