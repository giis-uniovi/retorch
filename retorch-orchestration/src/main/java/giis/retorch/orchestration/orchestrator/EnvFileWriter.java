/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.orchestrator;

import giis.retorch.orchestration.classifier.ResourceSerializer;
import giis.retorch.orchestration.config.CustomHook;
import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.model.TJob;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Writes the docker-compose environment file ({@code .retorch/envfiles/<tjob>.env}) of a TJob: its variables sorted
 * by name, followed by the optional {@code custom.env}.
 */
public class EnvFileWriter {

    private final RetorchPaths paths;

    public EnvFileWriter(RetorchPaths paths) {
        this.paths = paths;
    }

    /**
     * @param tJob   TJob that owns the file
     * @param config the CI configuration (tests base path and application URL)
     */
    public void write(TJob tJob, RetorchConfig config) throws IOException {
        String customEnv = new CustomHooks(paths).read(CustomHook.ENV);
        writePrepared(tJob, prepare(tJob, config, customEnv));
    }

    String prepare(TJob tJob, RetorchConfig config, String customEnv) {
        Map<String, String> environment = environmentOf(tJob, config);
        String id = TJobNames.idOf(tJob);
        StringBuilder contentEnvFile = new StringBuilder();
        contentEnvFile.append("# Environment file for the TJob: ").append(id);
        contentEnvFile.append("\n# like ports, docker images or the tjobname itself.\n");
        for (Map.Entry<String, String> entry : new TreeMap<>(environment).entrySet()) {
            contentEnvFile.append(toEnvVarName(entry.getKey())).append("=").append(entry.getValue()).append("\n");
        }
        return contentEnvFile.append(customEnv).toString();
    }

    void writePrepared(TJob tJob, String content) throws IOException {
        Path envFolder = paths.envFilesDir();
        Files.createDirectories(envFolder);
        Files.write(envFolder.resolve(TJobNames.idOf(tJob) + ".env"), content.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Placeholders and values of the environment ({@code .env}) file of a TJob: its name, the tests base path, the
     * docker image of every resource ({@code PLACEHOLDER;image}) and the application URL.
     */
    private static Map<String, String> environmentOf(TJob tJob, RetorchConfig config) {
        String id = TJobNames.idOf(tJob);
        Map<String, String> environment = new HashMap<>();
        environment.put("tjob_name", id);
        environment.put("testsBasePath", config.testsBasePath());
        environment.putAll(ResourceSerializer.dockerImages(tJob.getListResourceClasses()));
        environment.put("app-url", config.appUrl(id));
        return environment;
    }

    private static String toEnvVarName(String key) {
        return key.replaceAll("([a-z])([A-Z])", "$1_$2")
                  .replace('-', '_')
                  .toUpperCase(Locale.ROOT);
    }

}
