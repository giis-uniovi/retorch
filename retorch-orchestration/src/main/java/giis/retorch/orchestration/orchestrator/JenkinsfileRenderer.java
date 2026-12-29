/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.orchestrator;

import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.ExecutionPlan;
import giis.retorch.orchestration.model.TJob;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The {@code JenkinsfileRenderer} class derives the Jenkinsfile text from an {@code ExecutionPlan}. The pipeline is
 * written once in the {@code generictemplates/Jenkinsfile*.tmpl} templates (skeleton, stage, TJob...) and filled with
 * the same placeholder engine as the scripts. It is a pure function of its arguments: it only reads the templates from
 * the classpath and never touches the file system (see {@link OrchestrationWriter} for the side effects).
 */
public class JenkinsfileRenderer {

    private static final String TEMPLATES = "generictemplates/";

    private final String customJenkinsPostSteps;

    /** Renderer without custom steps in the {@code post { always { } }} block. */
    public JenkinsfileRenderer() {
        this("");
    }

    /**
     * @param customJenkinsPostSteps Jenkins steps inserted verbatim (not indented) in {@code post { always { } }}
     *                               (empty for none)
     */
    public JenkinsfileRenderer(String customJenkinsPostSteps) {
        this.customJenkinsPostSteps = customJenkinsPostSteps;
    }

    /**
     * Renders the whole pipeline of the plan.
     *
     * @param plan   plan with the activities sorted by stage
     * @param config the CI configuration (agent, SUT location, application URL, profiling)
     * @return the text of the pipeline file
     */
    public String render(ExecutionPlan plan, RetorchConfig config) {
        Map<String, String> values = new HashMap<>();
        values.put("${AGENT_LABEL}", config.agentCIName());
        values.put("${SUT_LOCATION}", config.sutLocation());
        values.put("${STAGES}", renderStages(plan, config));
        values.put("${PROFILING_USAGE_PROFILE_STAGE}", config.profiling() ? template("Jenkinsfile-usageprofile.tmpl") : "");
        values.put("${PROFILING_PUBLISH_STEPS}", config.profiling() ? template("Jenkinsfile-publish.tmpl") : "");
        values.put("${OPTIONAL_CUSTOM_POST_STEPS}", stripLastLineBreak(customJenkinsPostSteps));
        return TemplateEngine.render(template("Jenkinsfile.tmpl"), values) + "\n";
    }

    private String renderStages(ExecutionPlan plan, RetorchConfig config) {
        List<String> stages = new ArrayList<>();
        for (Map.Entry<Integer, LinkedList<Activity>> stage : plan.getSortedActivities().entrySet()) {
            String tJobs = stage.getValue().stream()
                    .map(activity -> renderTJob(activity.getTJob(), stage.getKey(), config))
                    .collect(Collectors.joining("\n"));
            Map<String, String> values = new HashMap<>();
            values.put("${STAGE}", String.valueOf(stage.getKey()));
            values.put("${TJOBS}", tJobs);
            stages.add(TemplateEngine.render(template("Jenkinsfile-stage.tmpl"), values));
        }
        return String.join("\n", stages);
    }

    /** A gateway activity joins the branches of the plan: it has neither resources nor test cases. */
    private static boolean isGateway(TJob tJob) {
        return tJob.getListResourceClasses().isEmpty() && tJob.getListTestCases().isEmpty();
    }

    /**
     * Whole directive of a {@code TJob}: deploy and wait for the {@code Resource}s, execute the {@code TestCase}s and
     * dispose the {@code Resource}s when the test execution is finished.
     */
    String renderTJob(TJob tJob, int stage, RetorchConfig config) {
        if (isGateway(tJob)) {
            return template("Jenkinsfile-gateway.tmpl");
        }
        String id = TJobNames.idOf(tJob);
        String resourceIds = tJob.getListResourceClasses().stream()
                .map(resource -> resource.getResourceID() + " ")
                .collect(Collectors.joining());
        Map<String, String> values = new HashMap<>();
        values.put("${TJOB}", id);
        values.put("${STAGE}", String.valueOf(stage));
        values.put("${RESOURCES}", resourceIds);
        values.put("${APP_URL}", config.appUrl(id));
        values.put("${TESTS}", String.join(",", TJobNames.testsOf(tJob)));
        return TemplateEngine.render(template("Jenkinsfile-tjob.tmpl"), values);
    }

    private static String template(String name) {
        return TemplateEngine.withoutHeader(TemplateEngine.load(TEMPLATES + name));
    }

    private static String stripLastLineBreak(String text) {
        return text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
    }
}
