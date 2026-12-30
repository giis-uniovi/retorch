/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.generator.OrchestrationGenerator;
import org.apache.commons.io.FileUtils;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static giis.retorch.orchestration.BashSupport.bashAvailable;
import static giis.retorch.orchestration.BashSupport.posix;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Runs the {@code export} of the generated {@code resourcemonitor.sh} with bash on fixture files and checks how the
 * rows of the containerized browsers are assigned to the TJobs. Skipped when bash is not available.
 */
public class ResourceMonitorExportTests {

    private static final String LIFECYCLE_HEADER = "tjobname;stage;COI-setup-start;COI-setup-end;setup-start;setup-end;"
            + "testexec-start;testexec-end;teardown-start;teardown-end;COI-teardown-start;COI-teardown-end";
    private static final String CHROME = "selenium/node-chrome:4";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private Path workspace;
    private Path scripts;
    private Path data;

    @Before
    public void generateScript() throws Exception {
        Assume.assumeTrue("bash is not available", bashAvailable());
        workspace = WorkspaceSupport.newWorkspace(tmp);
        WorkspaceSupport.addProperties(workspace, "profiling=true");
        WorkspaceSupport.generate(workspace, tmp.newFolder());
        scripts = workspace.resolve(".retorch/scripts");
        BashSupport.makeExecutable(scripts);
        browserTJobs("");
        data = workspace.resolve("retorchcostestimationdata/exec7");
        Files.createDirectories(data);
        Files.createDirectories(workspace.resolve("artifacts"));
    }

    /** Sets the TJobs that use a browser in the generated script (what the generator derives from the plan). */
    private void browserTJobs(String ids) throws Exception {
        Path script = scripts.resolve("resourcemonitor.sh");
        String text = GenericUtils.read(script);
        assertTrue("the script has the list of TJobs", text.matches("(?s).*\nBROWSER_TJOBS='[^']*'\n.*"));
        String replaced = text.replaceAll("(?m)^BROWSER_TJOBS='[^']*'$", "BROWSER_TJOBS='" + ids + "'");
        Files.write(script, replaced.getBytes(StandardCharsets.UTF_8));
    }

    private void write(Path file, String... lines) throws Exception {
        Files.write(file, (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    /** Two parallel TJobs of stage 0 (tjoba, tjobb) and a sequential one (tjobc) of stage 1. Times in ms. */
    private void writeLifecycle() throws Exception {
        write(workspace.resolve("artifacts/lifecycletimingsexecmain-7.csv"),
                LIFECYCLE_HEADER,
                "tjoba;0;100;900;1000;2000;2000;5000;5000;6000;10000;11000",
                "tjobb;0;100;900;1100;2100;2200;5200;5200;6100;10000;11000",
                "tjobc;1;100;900;7000;8000;8000;9000;9000;9500;10000;11000");
    }

    @Test
    public void testSequentialExportMatchesTheProfilerContract() throws Exception {
        write(workspace.resolve("artifacts/lifecycletimingsexecmain-7.csv"), LIFECYCLE_HEADER,
                "tjoba;0;1700000000;1700000010;1700000010;1700000020;1700000020;1700000060;1700000060;1700000070;1700000110;1700000120",
                "tjobb;1;1700000000;1700000010;1700000070;1700000080;1700000080;1700000100;1700000100;1700000110;1700000110;1700000120");
        List<String> expected = Files.readAllLines(GenericUtils.CONTRACT.resolve("usage.csv"), StandardCharsets.UTF_8);
        // The monitor copies these rows verbatim and derives the phase rows from the lifecycle file.
        write(data.resolve("resources-container.csv"), expected.stream()
                .filter(row -> row.startsWith("container;") || row.startsWith("sample;")).toArray(String[]::new));
        assertEquals(expected, export());
    }

    private List<String> export() throws Exception {
        return Files.readAllLines(runExport("https://github.com/giis-uniovi/retorch-st-petclinic.git", "main"), StandardCharsets.UTF_8)
                .stream().map(line -> line.replace("\r", "")).collect(java.util.stream.Collectors.toList());
    }

    /** Runs export with the GIT_URL (null: unset) and branch given and returns the usage file that it wrote (the only csv of artifacts). */
    private Path runExport(String gitUrl, String branch) throws Exception {
        Map<String, String> environment = new HashMap<>();
        environment.put("WORKSPACE", posix(workspace));
        environment.put("BUILD_NUMBER", "7");
        environment.put("BRANCH_NAME", branch);
        environment.put("GIT_URL", gitUrl);
        environment.put("SCRIPTS_FOLDER", posix(scripts));
        BashSupport.run(workspace, environment, posix(scripts.resolve("resourcemonitor.sh")), "export");
        try (java.util.stream.Stream<Path> files = Files.list(workspace.resolve("artifacts"))) {
            List<Path> usage = files.filter(f -> f.getFileName().toString().startsWith("usageprofile-"))
                    .collect(java.util.stream.Collectors.toList());
            assertEquals(usage.toString(), 1, usage.size());
            return usage.get(0);
        }
    }

    /** The name of the usage file written by export. */
    private String usageFileName(String gitUrl, String branch) throws Exception {
        Path file = runExport(gitUrl, branch);
        String name = file.getFileName().toString();
        Files.delete(file);
        return name;
    }

    /** The file that the consumer (generateusageprofile.sh) reads is the one that the producer writes: both call usagefile.sh. */
    @Test
    public void testUsageFileNameDependsOnTheSutBranchAndExecution() throws Exception {
        assertEquals("usageprofile-retorch-st-petclinic-main-7.csv",
                usageFileName("https://github.com/giis-uniovi/retorch-st-petclinic.git", "main"));
        assertEquals("usageprofile-retorch-st-petclinic-main-7.csv",
                usageFileName("https://github.com/giis-uniovi/retorch-st-petclinic", "main"));
        assertEquals("usageprofile-retorch-st-petclinic-main-7.csv",
                usageFileName("git@github.com:giis-uniovi/retorch-st-petclinic.git", "main"));
        assertEquals("usageprofile-retorch-st-petclinic-main-7.csv",
                usageFileName("https://github.com/giis-uniovi/retorch-st-petclinic.git/", "main"));
        assertEquals("usageprofile-repo-main-7.csv", usageFileName("git@host:repo.git", "main"));
        assertEquals("no GIT_URL: the system name given to the orchestrator",
                "usageprofile-SyntheticIntegration-main-7.csv", usageFileName(null, "main"));
        assertEquals("empty GIT_URL", "usageprofile-SyntheticIntegration-main-7.csv", usageFileName("", "main"));
        assertEquals("special characters", "usageprofile-my_repo_x-main-7.csv",
                usageFileName("https://github.com/org/my repo$x.git", "main"));
        assertEquals("slashes of the branch are removed, a dash separates the execution",
                "usageprofile-retorch-st-petclinic-featurex1-7.csv",
                usageFileName("https://github.com/giis-uniovi/retorch-st-petclinic.git", "feature/x1"));
        assertEquals("other characters of the branch", "usageprofile-retorch-st-petclinic-fix_bug_-7.csv",
                usageFileName("https://github.com/giis-uniovi/retorch-st-petclinic.git", "fix bug$"));
    }

    private void writeBrowsers() throws Exception {
        write(data.resolve("resources-browsers.csv"),
                "container;BROWSERS;;chrome-1;500;;;;;" + CHROME + ";1000;0",
                "sample;BROWSERS;;chrome-1;500;;80;1000;50;;;",        // before any TJob: dropped, but its disk is the baseline
                "sample;BROWSERS;;chrome-1;1050;;30;600;60;;;",        // only tjoba is in its set-up..tear-down
                "sample;BROWSERS;;chrome-1;2300;;40;1000;200;;;",      // test execution of tjoba and tjobb: split
                "sample;BROWSERS;;chrome-1;5500;;10;100;10;;;",        // tear-down of tjoba and tjobb: fallback, split
                "sample;BROWSERS;;chrome-1;6500;;90;900;90;;;",        // between the stages: dropped
                "container;BROWSERS;;video-1;8400;;;;;selenium/video:ffmpeg;500;7",
                "sample;BROWSERS;;video-1;8400;;20;300;10;;;",         // test execution of tjobc (disk baseline)
                "sample;BROWSERS;;video-1;8500;;20;300;30;;;",         // test execution of tjobc
                "sample;BROWSERS;;video-1;10500;;20;300;30;;;");       // after every TJob: dropped
    }

    private static List<String> browserRows(List<String> usage) {
        List<String> rows = new ArrayList<>();
        for (String line : usage) {
            if (line.contains("chrome-1") || line.contains("video-1")) {
                rows.add(line);
            }
        }
        return rows;
    }

    /** Without a list of TJobs that use a browser (see {@link #generateScript}) every TJob is a candidate. */
    @Test
    public void testBrowserRowsAreAssignedToTheTJobsByTimeWindow() throws Exception {
        writeLifecycle();
        writeBrowsers();
        write(data.resolve("resources-tjoba.csv"), "container;tjoba;;web-1;1000;;;;;app:1;5;0", "sample;tjoba;;web-1;2500;;100;50;7;;;");
        List<String> usage = export();
        assertTrue("normal rows untouched", usage.contains("sample;tjoba;;web-1;2500;;100;50;7;;;"));
        assertTrue(usage.contains("container;tjoba;;web-1;1000;;;;;app:1;5;0"));
        assertTrue(usage.contains("phase;tjoba;0;tjob-testexec;2000;5000;;;;;;"));
        // disk = growth of the writable layer since the first sample (50) split among the TJobs (never negative); the image
        // is shared by the 2 TJobs that used chrome-1: each keeps its full size (1000), the volumes are split
        assertEquals(Arrays.asList(
                "container;tjoba;0;chrome-1;1050;;;;;" + CHROME + ";1000;0",
                "sample;tjoba;0;chrome-1;1050;;30;600;10;;;",
                "sample;tjoba;0;chrome-1;2300;;20.00;500;75;;;",
                "container;tjobb;0;chrome-1;2300;;;;;" + CHROME + ";1000;0",
                "sample;tjobb;0;chrome-1;2300;;20.00;500;75;;;",
                "sample;tjoba;0;chrome-1;5500;;5.00;50;0;;;",
                "sample;tjobb;0;chrome-1;5500;;5.00;50;0;;;",
                "container;tjobc;1;video-1;8400;;;;;selenium/video:ffmpeg;500;7",
                "sample;tjobc;1;video-1;8400;;20;300;0;;;",
                "sample;tjobc;1;video-1;8500;;20;300;20;;;"), browserRows(usage));
    }

    @Test
    public void testOnlyTheTJobsThatUseABrowserReceiveItsRows() throws Exception {
        writeLifecycle();
        writeBrowsers();
        browserTJobs("tjobb tjobc");
        List<String> usage = export();
        // tjoba has no browser resource: 1050 is only inside its set-up..tear-down and is dropped, the rows shared with it
        // are not split and it has no container row
        assertEquals(Arrays.asList(
                "container;tjobb;0;chrome-1;2300;;;;;" + CHROME + ";1000;0",
                "sample;tjobb;0;chrome-1;2300;;40;1000;150;;;",
                "sample;tjobb;0;chrome-1;5500;;10;100;0;;;",
                "container;tjobc;1;video-1;8400;;;;;selenium/video:ffmpeg;500;7",
                "sample;tjobc;1;video-1;8400;;20;300;0;;;",
                "sample;tjobc;1;video-1;8500;;20;300;20;;;"), browserRows(usage));
    }

    @Test
    public void testExportWorksWithoutTheBrowsersFile() throws Exception {
        writeLifecycle();
        write(data.resolve("resources-tjoba.csv"), "sample;tjoba;;web-1;2500;;100;50;7;;;");
        List<String> usage = export();
        assertTrue(usage.contains("sample;tjoba;;web-1;2500;;100;50;7;;;"));
        assertTrue(browserRows(usage).isEmpty());
        assertFalse("the lifecycle file is consumed", Files.exists(workspace.resolve("artifacts/lifecycletimingsexecmain-7.csv")));
    }

    @Test
    public void testTeardownWithAndWithoutProfiling() throws Exception {
        checkTeardown(false, false);
        checkTeardown(true, false);
    }

    @Test
    public void testFailedConversionPreservesLifecycleInputAndReportsTheFailure() throws Exception {
        checkTeardown(true, true);
    }

    private void checkTeardown(boolean profiling, boolean failConversion) throws Exception {
        Path home = tmp.newFolder("handoff " + profiling).toPath();
        FileUtils.copyDirectory(new File(".retorch/configurations"), home.resolve(".retorch/configurations").toFile());
        WorkspaceSupport.generate(new OrchestrationGenerator(new RetorchPaths(home)).withProfiling(profiling), tmp.newFolder());
        Path generated = home.resolve(".retorch/scripts");
        BashSupport.makeExecutable(generated);
        Path dataDir = home.resolve("retorchcostestimationdata/exec7");
        Files.createDirectories(dataDir);
        Files.createDirectories(home.resolve("artifacts"));
        // writetime.sh leaves the final row open for the COI teardown timestamps.
        Files.write(dataDir.resolve("COI.data"), "setup-start;setup-end\n100;900".getBytes(StandardCharsets.UTF_8));
        Files.write(dataDir.resolve("tjoba.data"),
                "header\ntjoba;0;100;900;1000;2000;2000;5000;5000;6000".getBytes(StandardCharsets.UTF_8));
        Path lifecycle = home.resolve("artifacts/lifecycletimingsexecfeaturex-7.csv");
        Path usage = home.resolve("artifacts/usageprofile-SyntheticIntegration-featurex-7.csv");
        Path init = home.resolve("setup.bash");
        write(init, "docker() { echo called > \"$WORKSPACE/docker.log\"; }",
                failConversion ? "if [[ $0 == */resourcemonitor.sh ]]; then awk() { echo conversion-failed >&2; return 1; }; fi" : "");
        if (failConversion) {
            write(usage, "stale output");
        }
        Map<String, String> env = new HashMap<>();
        env.put("BASH_ENV", posix(init));
        env.put("WORKSPACE", posix(home));
        env.put("SCRIPTS_FOLDER", posix(generated));
        env.put("BUILD_NUMBER", "7");
        env.put("BRANCH_NAME", "feature/x");
        env.put("GIT_URL", "");
        String output = BashSupport.run(home, env, posix(generated.resolve("coilifecycles/coi-teardown.sh")));
        assertTrue(output, Files.exists(home.resolve("docker.log")));
        if (failConversion) {
            assertTrue(output, output.contains("conversion-failed"));
            assertTrue(output, output.contains("Lifecycle export failed."));
            assertFalse(output, output.contains("completed successfully"));
        }
        if (profiling && !failConversion) {
            assertFalse(Files.exists(lifecycle));
            assertTrue(GenericUtils.read(usage).contains("phase;tjoba;0;tjob-testexec;2000;5000"));
        } else {
            assertFalse(Files.exists(usage));
            assertTrue(GenericUtils.read(lifecycle).contains("tjoba;0;100;900;1000;2000;2000;5000;5000;6000;"));
        }
    }
}
