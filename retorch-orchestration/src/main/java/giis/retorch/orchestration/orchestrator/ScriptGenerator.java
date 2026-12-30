/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.orchestrator;

import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The {@code ScriptGenerator}  provides the methods that generate the different scripts for set-up, execute and
 * tear-down the COI and TJobs in the RETORCH orchestration generator
 */
public class ScriptGenerator {

    private static final String DIRECTORY_TEMPLATES = "generictemplates/";

    /**
     * Every template with the script it produces: the single table of the generator. {@code profilingOnly} scripts are
     * only generated when profiling is enabled.
     */
    private enum Template {
        TJOB_SETUP("basetjob-setup.sh", RetorchPaths::tjobScriptsDir, "tjob-setup.sh", false),
        TJOB_TEST_EXECUTION("basetjob-testexecution.sh", RetorchPaths::tjobScriptsDir, "tjob-testexecution.sh", false),
        TJOB_TEARDOWN("basetjob-teardown.sh", RetorchPaths::tjobScriptsDir, "tjob-teardown.sh", false),
        WAIT_FOR_SUT("base-waitforSUT.sh", RetorchPaths::scriptsDir, "waitforSUT.sh", false),
        WRITE_TIME("base-writetime.sh", RetorchPaths::scriptsDir, "writetime.sh", false),
        RESOURCE_MONITOR("base-resourcemonitor.sh", RetorchPaths::scriptsDir, "resourcemonitor.sh", true),
        USAGE_FILE("base-usagefile.sh", RetorchPaths::scriptsDir, "usagefile.sh", true),
        USAGE_PROFILE("base-generateusageprofile.sh", RetorchPaths::scriptsDir, "generateusageprofile.sh", true),
        COLLECT_DEBUG("base-collectdebug.sh", RetorchPaths::scriptsDir, "collectdebug.sh", false),
        STORE_CONTAINER_LOGS("base-storeContainerLogs.sh", RetorchPaths::scriptsDir, "storeContainerLogs.sh", false),
        PRINT_LOG("base-printLog.sh", RetorchPaths::scriptsDir, "printLog.sh", false),
        COI_SETUP("basecoi-setup.sh", RetorchPaths::coiScriptsDir, "coi-setup.sh", false),
        COI_TEARDOWN("basecoi-teardown.sh", RetorchPaths::coiScriptsDir, "coi-teardown.sh", false),
        SAVE_TJOB_LIFECYCLE_DATA("base-savetjoblifecycledata.sh", RetorchPaths::scriptsDir, "savetjoblifecycledata.sh", false);

        private final String templateFile;
        /** Folder (under {@code .retorch/scripts}) the script is written to. */
        private final Function<RetorchPaths, Path> folder;
        private final String outputFile;
        private final boolean profilingOnly;

        Template(String templateFile, Function<RetorchPaths, Path> folder, String outputFile, boolean profilingOnly) {
            this.templateFile = DIRECTORY_TEMPLATES + templateFile;
            this.folder = folder;
            this.outputFile = outputFile;
            this.profilingOnly = profilingOnly;
        }
    }

    private static final Logger log = LoggerFactory.getLogger(ScriptGenerator.class);
    private final RetorchConfig config;
    private final RetorchPaths paths;
    private final ScriptTemplateParameters parameters;

    /**
     * @param systemName system name given to the orchestrator: the name of the SUT in the usage file name when the
     *                   Jenkins variable GIT_URL is empty (see {@code usagefile.sh})
     */
    public ScriptGenerator(RetorchConfig config, RetorchPaths paths, String systemName) {
        this.config = config;
        this.paths = paths;
        this.parameters = new ScriptTemplateParameters(config, paths, systemName);
    }

    /**
     * Writes every script of the generator (the profiling ones only with profiling), see {@link TemplateEngine} for
     * the rules to fill the templates.
     *
     * @param browserTJobs  ids (lower case) of the TJobs that have a browser resource: the only ones that receive the
     *                      rows of the shared browsers when the usage file is exported (empty: all the TJobs); each id
     *                      must be a safe token because the list is written in {@code resourcemonitor.sh}
     * @param firstTJobName name (lower case) of the first TJob of the plan: the images of the SUT are built with its
     *                      environment file
     */
    public void generateScripts(List<String> browserTJobs, String firstTJobName) throws IOException {
        writePrepared(prepare(browserTJobs, firstTJobName));
    }

    Map<Path, String> prepare(List<String> browserTJobs, String firstTJobName) throws IOException {
        Map<String, String> values = parameters.values(browserTJobs, firstTJobName);
        Map<Path, String> scripts = new LinkedHashMap<>();
        for (Template template : Template.values()) {
            if (!template.profilingOnly || config.profiling()) {
                Path outputFile = template.folder.apply(paths).resolve(template.outputFile);
                scripts.put(outputFile, TemplateEngine.render(TemplateEngine.load(template.templateFile), values) + '\n');
            }
        }
        return scripts;
    }

    void writePrepared(Map<Path, String> scripts) throws IOException {
        for (Map.Entry<Path, String> script : scripts.entrySet()) {
            Files.createDirectories(script.getKey().getParent());
            Files.write(script.getKey(), script.getValue().getBytes(StandardCharsets.UTF_8));
            log.debug("File {} created", script.getKey());
        }
    }
}
