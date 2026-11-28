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
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Runs the {@code export} of the generated {@code resourcemonitor.sh} with bash on fixture files and checks how the
 * rows of the containerized browsers are assigned to the TJobs. Skipped when bash is not available.
 */
public class ResourceMonitorExportTests {

    private static final String HEADER = "kind;tjobname;stage;item;start;end;cpu_percent;mem_bytes;disk_bytes;image;image_bytes;volume_bytes";
    private static final String CHROME = "selenium/node-chrome:4";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private Path workspace;
    private Path scripts;
    private Path data;

    @Before
    public void generateScript() throws Exception {
        Assume.assumeTrue("bash is not available", bashAvailable());
        workspace = tmp.newFolder("ws").toPath();
        FileUtils.copyDirectory(new File(".retorch/configurations"), workspace.resolve(".retorch/configurations").toFile());
        Path properties = workspace.resolve(".retorch/configurations/retorchCI.properties");
        Files.write(properties, (new String(Files.readAllBytes(properties), StandardCharsets.UTF_8)
                + System.lineSeparator() + "profiling=true" + System.lineSeparator()).getBytes(StandardCharsets.UTF_8));
        new OrchestrationGenerator(new RetorchPaths(workspace)).generateJenkinsfile(
                "giis.retorch.orchestration.testdata.integration", "SyntheticIntegration", tmp.newFolder().getPath());
        scripts = workspace.resolve(".retorch/scripts");
        data = workspace.resolve("retorchcostestimationdata/exec7");
        Files.createDirectories(data);
        Files.createDirectories(workspace.resolve("artifacts"));
    }

    /** Git Bash when it is installed (on Windows the first bash of the PATH may be WSL, which has other paths), else bash. */
    private static String bash() {
        for (String candidate : new String[] {"C:/Program Files/Git/bin/bash.exe", "C:/Program Files/Git/usr/bin/bash.exe"}) {
            if (new File(candidate).isFile()) {
                return candidate;
            }
        }
        return "bash";
    }

    private static boolean bashAvailable() {
        try {
            Process p = new ProcessBuilder(bash(), "-c", "exit 0").redirectErrorStream(true).start();
            return p.waitFor(30, TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** The path as the bash of this machine understands it: /c/dir (Git Bash), /mnt/c/dir (WSL) or C:/dir. */
    private static String posix(Path p) throws Exception {
        String s = p.toAbsolutePath().toString().replace('\\', '/');
        if (!s.matches("^[A-Za-z]:.*")) {
            return s;
        }
        String drive = Character.toString(Character.toLowerCase(s.charAt(0)));
        for (String candidate : new String[] {"/" + drive + s.substring(2), "/mnt/" + drive + s.substring(2), s}) {
            Process check = new ProcessBuilder(bash(), "-c", "test -d '" + candidate + "'").start();
            if (check.waitFor(30, TimeUnit.SECONDS) && check.exitValue() == 0) {
                return candidate;
            }
        }
        return s;
    }

    private void write(Path file, String... lines) throws Exception {
        Files.write(file, (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    /** Two parallel TJobs of stage 0 (tjoba, tjobb) and a sequential one (tjobc) of stage 1. Times in ms. */
    private void writeLifecycle() throws Exception {
        write(workspace.resolve("artifacts/lifecycletimingsexecmain-7.csv"),
                "tjobname;stage;COI-setup-start;COI-setup-end;setup-start;setup-end;testexec-start;testexec-end;teardown-start;teardown-end;COI-teardown-start;COI-teardown-end",
                "tjoba;0;100;900;1000;2000;2000;5000;5000;6000;10000;11000",
                "tjobb;0;100;900;1100;2100;2200;5200;5200;6100;10000;11000",
                "tjobc;1;100;900;7000;8000;8000;9000;9000;9500;10000;11000");
    }

    private List<String> export() throws Exception {
        ProcessBuilder pb = new ProcessBuilder(bash(), posix(scripts.resolve("resourcemonitor.sh")), "export")
                .directory(workspace.toFile()).redirectErrorStream(true);
        pb.environment().put("WORKSPACE", posix(workspace));
        pb.environment().put("BUILD_NUMBER", "7");
        pb.environment().put("BRANCH_NAME", "main");
        pb.environment().put("SCRIPTS_FOLDER", posix(scripts));
        File log = tmp.newFile();
        pb.redirectOutput(log);
        Process p = pb.start();
        assertTrue(p.waitFor(60, TimeUnit.SECONDS));
        assertEquals(new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8), 0, p.exitValue());
        List<String> lines = new ArrayList<>();
        for (String line : Files.readAllLines(workspace.resolve("artifacts/usageprofile-main-7.csv"), StandardCharsets.UTF_8)) {
            lines.add(line.replace("\r", ""));
        }
        return lines;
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

    @Test
    public void testBrowserRowsAreAssignedToTheTJobsByTimeWindow() throws Exception {
        writeLifecycle();
        writeBrowsers();
        write(data.resolve("resources-tjoba.csv"), "container;tjoba;;web-1;1000;;;;;app:1;5;0", "sample;tjoba;;web-1;2500;;100;50;7;;;");
        List<String> usage = export();
        assertEquals(HEADER, usage.get(0));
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
    public void testExportWorksWithoutTheBrowsersFile() throws Exception {
        writeLifecycle();
        write(data.resolve("resources-tjoba.csv"), "sample;tjoba;;web-1;2500;;100;50;7;;;");
        List<String> usage = export();
        assertEquals(HEADER, usage.get(0));
        assertTrue(usage.contains("sample;tjoba;;web-1;2500;;100;50;7;;;"));
        assertTrue(browserRows(usage).isEmpty());
        assertFalse("the lifecycle file is consumed", Files.exists(workspace.resolve("artifacts/lifecycletimingsexecmain-7.csv")));
    }
}
