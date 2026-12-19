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
 * Runs the generated {@code collectdebug.sh} with bash on a fixture workspace and checks that target/testlogs is copied
 * as is to artifacts/debug/testlogs. Skipped when bash is not available.
 */
public class CollectDebugTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private Path workspace;
    private Path scripts;

    @Before
    public void generateScript() throws Exception {
        Assume.assumeTrue("bash is not available", bashAvailable());
        workspace = tmp.newFolder("ws").toPath();
        FileUtils.copyDirectory(new File(".retorch/configurations"), workspace.resolve(".retorch/configurations").toFile());
        new OrchestrationGenerator(new RetorchPaths(workspace)).generateJenkinsfile(
                "giis.retorch.orchestration.testdata.integration", "SyntheticIntegration", tmp.newFolder().getPath());
        scripts = workspace.resolve(".retorch/scripts");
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

    private void write(Path file, String content) throws Exception {
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private void collect() throws Exception {
        ProcessBuilder pb = new ProcessBuilder(bash(), posix(scripts.resolve("collectdebug.sh")))
                .directory(workspace.toFile()).redirectErrorStream(true);
        pb.environment().put("WORKSPACE", posix(workspace));
        pb.environment().put("SCRIPTS_FOLDER", posix(scripts));
        File log = tmp.newFile();
        pb.redirectOutput(log);
        Process p = pb.start();
        assertTrue(p.waitFor(60, TimeUnit.SECONDS));
        assertEquals(new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8), 0, p.exitValue());
    }

    private String read(String relative) throws Exception {
        return new String(Files.readAllBytes(workspace.resolve(relative)), StandardCharsets.UTF_8);
    }

    @Test
    public void testTestLogsAreCopiedAsIsAndTargetIsUntouched() throws Exception {
        write(workspace.resolve("target/testlogs/logtjoba-test.log"), "a");
        write(workspace.resolve("target/testlogs/log2026-08-19_23-29-50-tjobb-test.log"), "b");
        write(workspace.resolve("target/testlogs/screenshots/tjoba/s1.png"), "png");
        collect();
        assertEquals("a", read("artifacts/debug/testlogs/logtjoba-test.log"));
        assertEquals("b", read("artifacts/debug/testlogs/log2026-08-19_23-29-50-tjobb-test.log"));
        assertEquals("png", read("artifacts/debug/testlogs/screenshots/tjoba/s1.png"));
        // copied, not moved
        assertEquals("a", read("target/testlogs/logtjoba-test.log"));
        assertTrue(Files.exists(workspace.resolve("target/testlogs/screenshots/tjoba/s1.png")));
        // artifacts/ has no other sub-folder than debug/
        assertEquals(1, workspace.resolve("artifacts").toFile().list().length);
    }

    @Test
    public void testWithoutTestLogsFolderNothingIsDoneAndItDoesNotFail() throws Exception {
        collect();
        assertFalse(Files.exists(workspace.resolve("artifacts/debug/testlogs")));
    }
}
