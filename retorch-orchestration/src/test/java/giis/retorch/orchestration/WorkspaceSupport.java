/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.exception.RetorchException;
import giis.retorch.orchestration.generator.OrchestrationGenerator;
import org.apache.commons.io.FileUtils;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** A temporary workspace with the test configuration and the generation of the synthetic integration system in it. */
final class WorkspaceSupport {

    static final String SYSTEM = "SyntheticIntegration";

    private WorkspaceSupport() {
    }

    static Path newWorkspace(TemporaryFolder tmp) throws IOException {
        Path workspace = tmp.newFolder().toPath();
        FileUtils.copyDirectory(new File(".retorch/configurations"),
                workspace.resolve(".retorch/configurations").toFile());
        return workspace;
    }

    static Path withHooks(TemporaryFolder tmp) throws IOException {
        Path workspace = newWorkspace(tmp);
        FileUtils.copyDirectory(new File(".retorch/customscriptscode"),
                workspace.resolve(".retorch/customscriptscode").toFile());
        return workspace;
    }

    /** Appends lines to the {@code retorchCI.properties} of the workspace. */
    static void addProperties(Path workspace, String... lines) throws IOException {
        Path properties = new RetorchPaths(workspace).ciPropertiesFile();
        String added = System.lineSeparator() + String.join(System.lineSeparator(), lines);
        Files.write(properties, (GenericUtils.read(properties) + added).getBytes(StandardCharsets.UTF_8));
    }

    /** Generates the pipeline of the workspace, writing the Jenkinsfile to {@code out}, and returns it. */
    static String generate(Path workspace, File out) throws RetorchException, IOException {
        return generate(new OrchestrationGenerator(new RetorchPaths(workspace)), out);
    }

    static String generate(OrchestrationGenerator generator, File out) throws RetorchException, IOException {
        return generator.generateJenkinsfile("giis.retorch.orchestration.testdata.integration", SYSTEM, out.getPath());
    }
}
