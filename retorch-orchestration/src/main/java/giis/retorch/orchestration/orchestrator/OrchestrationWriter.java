/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.orchestrator;

import giis.retorch.orchestration.config.CustomHook;
import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.model.ExecutionPlan;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TJob;
import org.apache.commons.io.FileUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Edge of the orchestration: renders the pipeline ({@link JenkinsfileRenderer}, no side effects) and writes
 * everything the pipeline needs under {@code .retorch}: it cleans the scripts of a previous generation, writes the TJob
 * environment files, the scripts and, with profiling, the execution plan.
 */
public class OrchestrationWriter {

    private final RetorchPaths paths;

    public OrchestrationWriter(RetorchPaths paths) {
        this.paths = paths;
    }

    /**
     * @return the text of the Jenkinsfile (the caller decides where to write it)
     */
    public String generate(ExecutionPlan plan, RetorchConfig config) throws IOException {
        return generate(plan, config, null);
    }

    /**
     * @param systemName system name given to the orchestrator (the fallback name of the SUT in the usage file name)
     * @return the text of the Jenkinsfile (the caller decides where to write it)
     */
    public String generate(ExecutionPlan plan, RetorchConfig config, String systemName) throws IOException {
        List<TJob> jobs = plan.getTJobs();
        if (jobs.isEmpty()) {
            throw new IllegalArgumentException("The plan has no TJob with test cases");
        }
        CustomHooks hooks = new CustomHooks(paths);
        String pipeline = new JenkinsfileRenderer(hooks.read(CustomHook.JENKINS_POST)).render(plan, config);
        Pattern browserResource = config.browserResourcePattern();

        EnvFileWriter envFileWriter = new EnvFileWriter(paths);
        String customEnv = hooks.read(CustomHook.ENV);
        List<String> environments = new ArrayList<>();
        List<String> browserTJobs = new ArrayList<>();
        for (TJob tJob : jobs) {
            environments.add(envFileWriter.prepare(tJob, config, customEnv));
            if (usesBrowser(tJob, browserResource)) {
                browserTJobs.add(TJobNames.idOf(tJob));
            }
        }
        ScriptGenerator scriptGenerator = new ScriptGenerator(config, paths, systemName);
        Map<Path, String> scripts = scriptGenerator.prepare(browserTJobs, TJobNames.idOf(jobs.get(0)));

        if (Files.exists(paths.scriptsDir())) {
            FileUtils.deleteDirectory(paths.scriptsDir().toFile());
        }
        Files.deleteIfExists(paths.executionPlanFile());
        for (int i = 0; i < jobs.size(); i++) {
            envFileWriter.writePrepared(jobs.get(i), environments.get(i));
        }
        scriptGenerator.writePrepared(scripts);
        if (config.profiling()) {
            new ExecutionPlanWriter(paths).write(plan.getSortedActivities());
        }
        return pipeline;
    }

    /** True if any resource of the TJob matches the pattern that marks the browsers. */
    private static boolean usesBrowser(TJob tJob, Pattern browserResource) {
        for (Resource resource : tJob.getListResourceClasses()) {
            if (browserResource.matcher(resource.getResourceID()).find()) {
                return true;
            }
        }
        return false;
    }

}
