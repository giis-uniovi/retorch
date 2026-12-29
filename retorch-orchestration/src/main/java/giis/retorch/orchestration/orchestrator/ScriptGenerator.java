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
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The {@code ScriptGenerator}  provides the methods that generate the different scripts for set-up, execute and
 * tear-down the COI and TJobs in the RETORCH orchestration generator
 */
public class ScriptGenerator {

    private static final String DIRECTORY_TEMPLATES = "generictemplates/";

    /** Which of the two generation steps writes a script. */
    private enum Phase { TJOB, COI }

    /**
     * Every template with the script it produces: the single table of the generator. {@code profilingOnly} scripts are
     * only generated when profiling is enabled.
     */
    private enum Template {
        TJOB_SETUP("basetjob-setup.sh", RetorchPaths::tjobScriptsDir, "tjob-setup.sh", Phase.TJOB, false),
        TJOB_TEST_EXECUTION("basetjob-testexecution.sh", RetorchPaths::tjobScriptsDir, "tjob-testexecution.sh", Phase.TJOB, false),
        TJOB_TEARDOWN("basetjob-teardown.sh", RetorchPaths::tjobScriptsDir, "tjob-teardown.sh", Phase.TJOB, false),
        WAIT_FOR_SUT("base-waitforSUT.sh", RetorchPaths::scriptsDir, "waitforSUT.sh", Phase.TJOB, false),
        WRITE_TIME("base-writetime.sh", RetorchPaths::scriptsDir, "writetime.sh", Phase.TJOB, false),
        RESOURCE_MONITOR("base-resourcemonitor.sh", RetorchPaths::scriptsDir, "resourcemonitor.sh", Phase.TJOB, true),
        USAGE_FILE("base-usagefile.sh", RetorchPaths::scriptsDir, "usagefile.sh", Phase.TJOB, true),
        USAGE_PROFILE("base-generateusageprofile.sh", RetorchPaths::scriptsDir, "generateusageprofile.sh", Phase.TJOB, true),
        COLLECT_DEBUG("base-collectdebug.sh", RetorchPaths::scriptsDir, "collectdebug.sh", Phase.TJOB, false),
        STORE_CONTAINER_LOGS("base-storeContainerLogs.sh", RetorchPaths::scriptsDir, "storeContainerLogs.sh", Phase.TJOB, false),
        PRINT_LOG("base-printLog.sh", RetorchPaths::scriptsDir, "printLog.sh", Phase.TJOB, false),
        COI_SETUP("basecoi-setup.sh", RetorchPaths::coiScriptsDir, "coi-setup.sh", Phase.COI, false),
        COI_TEARDOWN("basecoi-teardown.sh", RetorchPaths::coiScriptsDir, "coi-teardown.sh", Phase.COI, false),
        SAVE_TJOB_LIFECYCLE_DATA("base-savetjoblifecycledata.sh", RetorchPaths::scriptsDir, "savetjoblifecycledata.sh", Phase.COI, false);

        private final String templateFile;
        /** Folder (under {@code .retorch/scripts}) the script is written to. */
        private final Function<RetorchPaths, Path> folder;
        private final String outputFile;
        private final Phase phase;
        private final boolean profilingOnly;

        Template(String templateFile, Function<RetorchPaths, Path> folder, String outputFile, Phase phase,
                 boolean profilingOnly) {
            this.templateFile = DIRECTORY_TEMPLATES + templateFile;
            this.folder = folder;
            this.outputFile = outputFile;
            this.phase = phase;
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
     * @param browserTJobs ids (lower case) of the TJobs that have a browser resource: the only ones that receive the
     *                     rows of the shared browsers when the usage file is exported (empty: all the TJobs); each id
     *                     must be a safe token because the list is written in {@code resourcemonitor.sh}
     */
    public void generateScriptsTJob(List<String> browserTJobs) throws IOException {
        checkFolderExists(paths.tjobScriptsDir());
        generate(Phase.TJOB, parameters.tjob(browserTJobs));
    }

    /**
     * @param firstTJobName name (lower case) of the first TJob of the plan: the images of the SUT are built with its
     *                      environment file
     */
    public void generateScriptsCOI(String firstTJobName) throws IOException {
        checkFolderExists(paths.coiScriptsDir());
        generate(Phase.COI, parameters.coi(firstTJobName));
    }

    private void generate(Phase phase, Map<String, String> mapValues) throws IOException {
        for (Template template : Template.values()) {
            if (template.phase == phase && (!template.profilingOnly || config.profiling())) {
                replacePlaceholderTemplate(mapValues, template.templateFile,
                        template.folder.apply(paths).resolve(template.outputFile));
            }
        }
    }

    private static void checkFolderExists(Path directoryPath) throws IOException {
        if (!Files.exists(directoryPath)) {
            Files.createDirectories(directoryPath);
            log.debug("Directory created successfully.");
        } else {
            log.debug("The directory {} already exists.", directoryPath);
        }
    }

    /**
     * Replaces placeholders in the template with values from the configurations map and writes the result to an output
     * file (see {@link TemplateEngine} for the rules).
     *
     * @param inputTemplate String with the path of the input file
     * @param values        the map with the different configuration values
     * @param outputFile    String with the location of the output file
     */
    public void replacePlaceholderTemplate(Map<String, String> values, String inputTemplate, Path outputFile)
            throws IOException {
        String text = TemplateEngine.render(TemplateEngine.load(inputTemplate), values);
        Files.write(outputFile, (text + '\n').getBytes(StandardCharsets.UTF_8));
        log.debug("File {} created from {}", outputFile, inputTemplate);
    }
}
