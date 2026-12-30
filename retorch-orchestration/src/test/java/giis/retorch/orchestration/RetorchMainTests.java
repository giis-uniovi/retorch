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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
        Path workspace = WorkspaceSupport.withHooks(tmp);
        runChild(workspace, RetorchMain.class, PACKAGE, "SyntheticIntegration", out.getPath(), "--no-profiling");
        IntegrationUtils.testStringAgainstPath(OrchestrationIntegrationTests.EXPECTED_OUTPUT_PATH + "outputTestIntegration",
                GenericUtils.read(jenkinsfile.toPath()));
        assertTrue(jenkinsfile.delete());

        // with and without the trailing separator the file is out/Jenkinsfile (it used to be outJenkinsfile)
        runChild(workspace, RetorchMain.class, "--lenient", PACKAGE, "SyntheticIntegration", out.getPath() + File.separator);
        assertTrue(jenkinsfile.exists());
        assertFalse(new File(out.getParentFile(), "outJenkinsfile").exists());

        // A child process gives the fallback its own working directory.
        Path sentinel = workspace.getParent().resolve("Jenkinsfile");
        Files.write(sentinel, "sentinel".getBytes(StandardCharsets.UTF_8));
        runChild(workspace, RetorchMain.class, PACKAGE, "SyntheticIntegration", workspace.resolve("missing").toString());
        assertTrue(Files.exists(workspace.resolve("Jenkinsfile")));
        assertEquals("sentinel", GenericUtils.read(sentinel));
    }

    @Test
    public void testRepeatedRunsRestoreLoaderAndReleaseDependencyJar() throws Exception {
        Path workspace = WorkspaceSupport.withHooks(tmp);
        runChild(workspace, ClassloaderProbe.class, tmp.newFolder("probe output").getPath());
    }

    private void runChild(Path workspace, Class<?> entryPoint, String... args) throws Exception {
        String[] entries = System.getProperty("java.class.path").split(Pattern.quote(File.pathSeparator));
        for (int i = 0; i < entries.length; i++) {
            entries[i] = new File(entries[i]).getAbsolutePath();
        }
        List<String> command = new ArrayList<>();
        command.add(new File(System.getProperty("java.home"), "bin/java").getPath());
        command.add("-cp");
        command.add(String.join(File.pathSeparator, entries));
        command.add(entryPoint.getName());
        command.addAll(Arrays.asList(args));
        Path logFile = workspace.resolve("child.log");
        Process process = new ProcessBuilder(command).directory(workspace.toFile()).redirectErrorStream(true)
                .redirectOutput(logFile.toFile()).start();
        boolean finished = process.waitFor(60, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
        }
        assertTrue("Child timed out; output: " + GenericUtils.read(logFile), finished);
        assertEquals("Child output: " + GenericUtils.read(logFile), 0, process.exitValue());
    }

}
