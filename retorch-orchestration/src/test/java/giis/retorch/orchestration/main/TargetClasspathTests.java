/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.main;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

public class TargetClasspathTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void testMissingFolderGivesNothing() throws Exception {
        assertEquals(Collections.emptyList(), TargetClasspath.find(tmp.getRoot().toPath().resolve("target")));
    }

    @Test
    public void testNestedTestClassesAndDependencyJars() throws Exception {
        Path target = tmp.newFolder("target").toPath();
        Path testClasses = Files.createDirectories(target.resolve("a/b/test-classes"));
        Path jar = Files.createFile(Files.createDirectories(target.resolve("a/dependency")).resolve("lib.jar"));
        Files.createFile(target.resolve("a/dependency/notes.txt"));

        assertEquals(Arrays.asList(url(testClasses), url(jar)), TargetClasspath.find(target));
    }

    @Test
    public void testFoldersBelowTheDepthLimitsAreIgnored() throws Exception {
        Path target = tmp.newFolder("target").toPath();
        Files.createDirectories(target.resolve("a/b/c/test-classes"));
        Files.createFile(Files.createDirectories(target.resolve("a/b/dependency")).resolve("lib.jar"));

        assertEquals(Collections.emptyList(), TargetClasspath.find(target));
    }

    private static URL url(Path path) throws Exception {
        return path.toUri().toURL();
    }
}
