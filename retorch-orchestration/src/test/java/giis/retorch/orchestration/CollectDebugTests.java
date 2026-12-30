/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static giis.retorch.orchestration.BashSupport.bashAvailable;
import static giis.retorch.orchestration.BashSupport.posix;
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
        workspace = WorkspaceSupport.newWorkspace(tmp);
        WorkspaceSupport.generate(workspace, tmp.newFolder());
        scripts = workspace.resolve(".retorch/scripts");
    }

    private void write(Path file, String content) throws Exception {
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private void collect() throws Exception {
        Map<String, String> environment = new HashMap<>();
        environment.put("WORKSPACE", posix(workspace));
        environment.put("SCRIPTS_FOLDER", posix(scripts));
        BashSupport.run(workspace, environment, posix(scripts.resolve("collectdebug.sh")));
    }

    private String read(String relative) throws Exception {
        return GenericUtils.read(workspace.resolve(relative));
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
