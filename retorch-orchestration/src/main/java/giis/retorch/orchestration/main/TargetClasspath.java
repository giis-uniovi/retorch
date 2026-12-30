/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.main;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Finds what has to be added to the classpath so that the annotated tests of a project can be loaded from its
 * {@code target} folder: the compiled test classes and the dependency jars (for transitive dependencies such as
 * Selenium). Some folders below {@code target} are accepted to handle non standard Maven output paths.
 */
final class TargetClasspath {

    private static final Logger log = LoggerFactory.getLogger(TargetClasspath.class);

    private TargetClasspath() {
    }

    /**
     * @return the {@code test-classes} folders (up to depth 3) followed by the jars of the {@code dependency} folders
     * (up to depth 2); empty if the folder does not exist
     */
    static List<URL> find(Path targetDir) throws IOException {
        List<URL> urls = new ArrayList<>();
        if (!Files.exists(targetDir)) {
            return urls;
        }
        for (Path testClasses : directoriesNamed(targetDir, 3, "test-classes")) {
            add(urls, testClasses);
        }
        for (Path dependencies : directoriesNamed(targetDir, 2, "dependency")) {
            try (Stream<Path> files = Files.walk(dependencies, 1)) {
                files.filter(file -> file.toString().endsWith(".jar")).forEach(jar -> add(urls, jar));
            } catch (IOException e) {
                log.warn("Could not scan dependency dir {}: {}", dependencies, e.getMessage());
            }
        }
        return urls;
    }

    private static List<Path> directoriesNamed(Path root, int depth, String name) throws IOException {
        try (Stream<Path> walk = Files.walk(root, depth, FileVisitOption.FOLLOW_LINKS)) {
            return walk.filter(path -> Files.isDirectory(path) && path.getFileName().toString().equals(name))
                    .collect(Collectors.toList());
        }
    }

    private static void add(List<URL> urls, Path path) {
        try {
            urls.add(path.toUri().toURL());
            log.debug("Added to classpath: {}", path);
        } catch (MalformedURLException e) {
            log.warn("Could not add {} to classpath: {}", path, e.getMessage());
        }
    }
}
