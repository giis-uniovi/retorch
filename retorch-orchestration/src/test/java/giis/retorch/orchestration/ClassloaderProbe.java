/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.orchestration.main.RetorchMain;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

/** Child-process probe for loader restoration and release of target dependency jars. */
public class ClassloaderProbe {
    public static void main(String[] args) throws Exception {
        Path jar = Paths.get("target/dependency/probe.jar");
        Files.createDirectories(jar.getParent());
        ClassLoader original = Thread.currentThread().getContextClassLoader();
        for (int i = 0; i < 2; i++) {
            writeProbeJar(jar);
            int status = RetorchMain.run(new String[] {"giis.retorch.orchestration.testdata.integration",
                    "SyntheticIntegration", args[0], "--no-profiling"});
            if (status != RetorchMain.EXIT_OK || Thread.currentThread().getContextClassLoader() != original) {
                throw new AssertionError("Loader not restored after successful generation");
            }
            Files.delete(jar);
            writeProbeJar(jar);
            status = RetorchMain.run(new String[] {"missing.package", "SyntheticIntegration", args[0]});
            if (status != RetorchMain.EXIT_FAILURE || Thread.currentThread().getContextClassLoader() != original) {
                throw new AssertionError("Loader not restored after failed generation");
            }
            Files.delete(jar);
        }
    }

    private static void writeProbeJar(Path jar) throws Exception {
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("probe.txt"));
            out.closeEntry();
        }
    }
}
