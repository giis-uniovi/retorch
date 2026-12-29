/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import ch.qos.logback.classic.Level;
import giis.retorch.orchestration.main.RetorchMain;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * The command line: exit codes and the place of the Jenkinsfile.
 */
public class RetorchMainTests {

    private static final String PACKAGE = "giis.retorch.orchestration.testdata.integration";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    @Rule
    public final TestLog log = new TestLog(RetorchMain.class);

    private static int run(String... args) {
        return RetorchMain.run(args);
    }

    private void assertUsageError(String error, String... args) {
        int previous = log.messages(Level.ERROR).size();
        assertEquals(RetorchMain.EXIT_USAGE, run(args));
        List<String> messages = log.messages(Level.ERROR);
        assertEquals(error, messages.get(previous));
        assertTrue("the usage is shown after the error", messages.get(previous + 1).startsWith("Usage: java -jar "));
    }

    @Test
    public void testUsageErrorsAndHelp() {
        String expected = "Expected 3 arguments (rootPackageNameTests, systemName, jenkinsFilePath) but got ";
        assertUsageError(expected + 0);
        assertUsageError(expected + 2, "a", "b");
        assertUsageError(expected + 4, "a", "b", "c", "d");
        assertUsageError("Unknown option --verbose", "a", "b", "c", "--verbose");
        assertUsageError("--profiling and --no-profiling cannot be used together", "a", "b", "c", "--profiling", "--no-profiling");

        int previous = log.messages(Level.ERROR).size();
        assertEquals("a repeated option is not an error", RetorchMain.EXIT_OK, run("--profiling", "--profiling", "--help"));
        assertTrue(log.messages(Level.ERROR).get(previous).startsWith("Usage: java -jar "));
    }

    @Test
    public void testGenerationFailureIsExitCodeTwo() throws Exception {
        String out = tmp.newFolder("out").getPath();
        assertEquals(RetorchMain.EXIT_FAILURE, run("package.that.does.not.exist", "SyntheticIntegration", out));
        assertEquals(RetorchMain.EXIT_FAILURE, run(PACKAGE, "NoSuchSystem", out));
    }

    @Test
    public void testJenkinsfileIsWrittenInsideTheGivenDirectory() throws Exception {
        File out = tmp.newFolder("out");
        File jenkinsfile = new File(out, "Jenkinsfile");
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        // as in the standalone jar: the tests are not in the classpath, they are found in target/test-classes
        ClassLoader withoutTests = new ClassLoader(original) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.startsWith(PACKAGE)) {
                    throw new ClassNotFoundException(name);
                }
                return super.loadClass(name, resolve);
            }

            @Override
            public URL getResource(String name) {
                return name.startsWith(PACKAGE.replace('.', '/')) ? null : super.getResource(name);
            }
        };
        Thread.currentThread().setContextClassLoader(withoutTests);
        try {
            assertEquals(RetorchMain.EXIT_OK, run(PACKAGE, "SyntheticIntegration", out.getPath(), "--no-profiling"));
            assertSame("the class loader is restored", withoutTests, Thread.currentThread().getContextClassLoader());
        } finally {
            Thread.currentThread().setContextClassLoader(original);
        }
        IntegrationUtils.testStringAgainstPath(OrchestrationIntegrationTests.EXPECTED_OUTPUT_PATH + "outputTestIntegration",
                GenericUtils.read(jenkinsfile.toPath()));
        assertTrue(jenkinsfile.delete());

        // with and without the trailing separator the file is out/Jenkinsfile (it used to be outJenkinsfile)
        assertEquals(RetorchMain.EXIT_OK,
                run("--lenient", PACKAGE, "SyntheticIntegration", out.getPath() + File.separator));
        assertTrue(jenkinsfile.exists());
        assertFalse(new File(out.getParentFile(), "outJenkinsfile").exists());

        // a folder that does not exist is replaced by the working directory
        File inWorkingDirectory = new File("Jenkinsfile");
        try {
            assertEquals(RetorchMain.EXIT_OK, run(PACKAGE, "SyntheticIntegration", new File(out, "missing").getPath()));
            assertTrue(inWorkingDirectory.exists());
        } finally {
            Files.deleteIfExists(inWorkingDirectory.toPath());
        }
    }
}
