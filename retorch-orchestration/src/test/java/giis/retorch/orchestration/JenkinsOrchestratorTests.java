/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.orchestration.exception.EmptyInputException;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.exception.InvalidPlanException;
import giis.retorch.orchestration.model.ExecutionPlan;
import giis.retorch.orchestration.orchestrator.ExecutionPlanWriter;
import giis.retorch.orchestration.orchestrator.OrchestrationWriter;
import org.junit.Before;
import org.junit.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * {@code JenkinsOrchestratorTests} class provides the tests that validates the generation of scripting code and
 * the different scripts of the {@code OrchestrationWriter} component.
 */
public class JenkinsOrchestratorTests {

    private static final String EXPECTED_OUTPUT_PATH = "src/test/resources/expected_out/";

    private final Logger logger = LoggerFactory.getLogger(JenkinsOrchestratorTests.class);
    private ExecutionPlan plan;

    /** Renders the plan and writes the scripts and env files under the working directory. */
    private String generate(ExecutionPlan planToGenerate) throws Exception {
        RetorchPaths paths = new RetorchPaths();
        return new OrchestrationWriter(paths).generate(planToGenerate, RetorchConfig.load(paths));
    }
    private OrchestratorUtils utils;

    @Before
    public void setUp() {
        utils = new OrchestratorUtils();
    }

    @Test
    public void testUnitArchOrchExecutionPlanGraphHasValidDependencies() throws Exception {
        plan = ExecutionPlan.fromActivities(utils.getListComplexActivities());
        Map<Integer, LinkedList<Activity>> activities = plan.getSortedActivities();

        ExecutionPlanWriter.PlanFile planFile =
                new ExecutionPlanWriter(new RetorchPaths()).toPlanFile(activities);

        Map<String, Integer> stageById = new HashMap<>();
        for (ExecutionPlanWriter.Node node : planFile.tjobs) {
            stageById.put(node.id, node.stage);
        }
        assertEquals(activities.values().stream().mapToInt(List::size).sum(), planFile.tjobs.size());
        for (ExecutionPlanWriter.Node node : planFile.tjobs) {
            assertEquals(node.id, node.id.toLowerCase(Locale.ROOT));
            assertEquals("each dependency appears once", node.predecessors.size(),
                    new HashSet<>(node.predecessors).size());
            for (String predecessor : node.predecessors) {
                assertTrue("unknown predecessor " + predecessor, stageById.containsKey(predecessor));
                assertTrue("a predecessor must run in an earlier stage",
                        stageById.get(predecessor) < node.stage);
            }
        }
    }

    @Test
    public void testUnitArchOrchValidComplexGraph() throws Exception {
        String expectedOutputPath = EXPECTED_OUTPUT_PATH + "/outputTestUnitArchOrchValidComplexGraph";
        List<Activity> listComplexActivities = utils.getListComplexActivities();

        plan = ExecutionPlan.fromActivities(listComplexActivities);
        String actualOutput = generate(plan);

        utils.compareOutputToFile(expectedOutputPath, actualOutput);
        logger.debug("Starting to check the env files");
        utils.checkTJobEnvFiles("", 10);
    }

    @Test
    public void testUnitArchOrchValidSimpleGraph() throws Exception {
        String expectedOutputPath = EXPECTED_OUTPUT_PATH + "/outputTestUnitArchOrchValidSimpleGraph";

        List<Activity> listSimpleActivities = utils.getListSimpleActivities();
        plan = ExecutionPlan.fromActivities(listSimpleActivities);
        String executionPipeline = generate(plan);

        utils.compareOutputToFile(expectedOutputPath, executionPipeline);
        //Checking that the scripts were created correctly:
        utils.checkTJobEnvFiles("", 5);
        checkScriptsGenerated();
    }
    public void checkScriptsGenerated() throws IOException {
        String expOutputFolder = "src/test/resources/expected_out/scriptler/";
        String actualOutputFolder = ".retorch/scripts/";
        utils.compareFiles(expOutputFolder + "tjob-teardown.sh", actualOutputFolder + "tjoblifecycles/tjob-teardown.sh");
        utils.compareFiles(expOutputFolder + "tjob-setup.sh", actualOutputFolder + "tjoblifecycles/tjob-setup.sh");
        utils.compareFiles(expOutputFolder + "tjob-testexecution.sh", actualOutputFolder + "tjoblifecycles/tjob" +
                "-testexecution.sh");
        utils.compareFiles(expOutputFolder + "storeContainerLogs.sh", actualOutputFolder + "storeContainerLogs.sh");
        utils.compareFiles(expOutputFolder + "waitforSUT.sh", actualOutputFolder + "waitforSUT.sh");
        utils.compareFiles(expOutputFolder + "writetime.sh", actualOutputFolder + "writetime.sh");
        utils.compareFiles(expOutputFolder + "coi-setup.sh", actualOutputFolder + "coilifecycles/coi-setup.sh");
        utils.compareFiles(expOutputFolder + "coi-teardown.sh", actualOutputFolder + "coilifecycles/coi-teardown.sh");
        utils.compareFiles(expOutputFolder + "savetjoblifecycledata.sh", actualOutputFolder + "savetjoblifecycledata.sh");
        utils.compareFiles(expOutputFolder + "printLog.sh", actualOutputFolder + "printLog.sh");
        utils.compareFiles(expOutputFolder + "collectdebug.sh", actualOutputFolder + "collectdebug.sh");

    }

    @Test
    public void testUnitArchOrchProfilingOptionAddsMeasurementAndUsageProfile() throws Exception {
        System.setProperty("retorch.profiling", "true");
        try {
            List<Activity> listSimpleActivities = utils.getListSimpleActivities();
            plan = ExecutionPlan.fromActivities(listSimpleActivities);
            String executionPipeline = generate(plan);

            String expFolder = EXPECTED_OUTPUT_PATH + "/profiling/";
            String actualFolder = ".retorch/scripts/";
            utils.compareOutputToFile(expFolder + "outputTestUnitArchOrchValidSimpleGraph", executionPipeline);
            utils.compareFiles(expFolder + "tjob-setup.sh", actualFolder + "tjoblifecycles/tjob-setup.sh");
            utils.compareFiles(expFolder + "tjob-teardown.sh", actualFolder + "tjoblifecycles/tjob-teardown.sh");
            utils.compareFiles(expFolder + "savetjoblifecycledata.sh", actualFolder + "savetjoblifecycledata.sh");
            utils.compareFiles(expFolder + "resourcemonitor.sh", actualFolder + "resourcemonitor.sh");
            utils.compareFiles(expFolder + "coi-setup.sh", actualFolder + "coilifecycles/coi-setup.sh");
            utils.compareFiles(expFolder + "coi-teardown.sh", actualFolder + "coilifecycles/coi-teardown.sh");
            utils.compareFiles(expFolder + "generateusageprofile.sh", actualFolder + "generateusageprofile.sh");
            utils.compareFiles(expFolder + "usagefile.sh", actualFolder + "usagefile.sh");
            utils.compareFiles(expFolder + "collectdebug.sh", actualFolder + "collectdebug.sh");
            utils.compareFiles(expFolder + "executionplan.json", ".retorch/executionplan.json");
        } finally {
            System.clearProperty("retorch.profiling");
        }
    }

    @Test
    public void testSystemNameIsASafeTokenInTheUsageFileHelper() throws Exception {
        plan = ExecutionPlan.fromActivities(utils.getListSimpleActivities());
        RetorchPaths paths = new RetorchPaths();
        RetorchConfig config = RetorchConfig.load(paths).withProfiling(true);
        new OrchestrationWriter(paths).generate(plan, config, "Pet Clinic'; rm -rf /; echo '");
        String helper = GenericUtils.read(Paths.get(".retorch/scripts/usagefile.sh"));
        assertTrue(helper, helper.contains("SUT_NAME_DEFAULT='Pet_Clinic___rm_-rf____echo__'"));
        new OrchestrationWriter(paths).generate(plan, config, "");
        helper = GenericUtils.read(Paths.get(".retorch/scripts/usagefile.sh"));
        assertTrue("empty name: default", helper.contains("SUT_NAME_DEFAULT='sut'"));
    }

    @Test
    public void testUnitArchOrchWithoutProfilingGeneratesNoMeasurementNorUsageProfile() throws Exception {
        plan = ExecutionPlan.fromActivities(utils.getListSimpleActivities());
        String executionPipeline = generate(plan);
        assertFalse(executionPipeline.contains("Usage-Profile"));
        assertFalse(executionPipeline.contains("publishHTML"));
        assertFalse(Files.exists(Paths.get(".retorch/scripts/resourcemonitor.sh")));
        assertFalse(Files.exists(Paths.get(".retorch/scripts/generateusageprofile.sh")));
        assertFalse(Files.exists(Paths.get(".retorch/scripts/usagefile.sh")));
        assertFalse(Files.exists(Paths.get(".retorch/executionplan.json")));
    }

    @Test
    public void testUnitArchOrchCustomCoiTearDownAndJenkinsPostHooks() throws Exception {
        Path coiTearDown = Paths.get(".retorch/customscriptscode/custom-coi-teardown");
        Path jenkinsPost = Paths.get(".retorch/customscriptscode/custom-jenkins-post");
        Files.write(coiTearDown, "echo coverage-report".getBytes(StandardCharsets.UTF_8));
        Files.write(jenkinsPost, "      archiveArtifacts artifacts: 'coverage/*.xml'"
                .getBytes(StandardCharsets.UTF_8));
        try {
            plan = ExecutionPlan.fromActivities(utils.getListSimpleActivities());
            String pipeline = generate(plan);

            String coiScript = GenericUtils.read(Paths.get(".retorch/scripts/coilifecycles/coi-teardown.sh"));
            assertTrue(coiScript.contains("echo coverage-report"));
            assertTrue(pipeline.contains("      archiveArtifacts artifacts: 'coverage/*.xml'\n      archiveArtifacts artifacts: 'artifacts/debug/**/*.*"));
        } finally {
            Files.deleteIfExists(coiTearDown);
            Files.deleteIfExists(jenkinsPost);
        }
    }

    @Test
    public void testUnitArchOrchCustomTjobTearDownRunsBeforeTheContainersAreRemoved() throws Exception {
        plan = ExecutionPlan.fromActivities(utils.getListSimpleActivities());
        generate(plan);
        String script = GenericUtils.read(Paths.get(".retorch/scripts/tjoblifecycles/tjob-teardown.sh"));
        assertTrue(script.indexOf("Start executing custom commands") < script.indexOf("down --volumes"));
    }

    @Test
    public void testUnitArchOrchCustomUsageProfileHookIsInsertedInTheScript() throws Exception {
        Path hook = Paths.get(".retorch/customscriptscode/custom-usageprofile");
        Files.write(hook, "echo preparing-the-profiling-jar".getBytes(StandardCharsets.UTF_8));
        try {
            plan = ExecutionPlan.fromActivities(utils.getListSimpleActivities());
            RetorchPaths paths = new RetorchPaths();
            new OrchestrationWriter(paths).generate(plan, RetorchConfig.load(paths).withProfiling(true));
            String script = GenericUtils.read(Paths.get(".retorch/scripts/generateusageprofile.sh"));
            assertTrue(script.contains("echo preparing-the-profiling-jar"));
            assertTrue("the hook runs before the jar is looked for",
                    script.indexOf("preparing-the-profiling-jar") < script.indexOf("Downloading the profiling tool"));
        } finally {
            Files.deleteIfExists(hook);
        }
    }

    @Test(expected = EmptyInputException.class)
    public void testUnitArchOrchInvalidNoActivities() throws Exception {
        plan = ExecutionPlan.fromActivities(new LinkedList<>());
    }

    @Test(expected = InvalidPlanException.class)
    public void testUnitArchOrchInvalidNoInitialAndFinalActivities() throws Exception {
        List<Activity> listSimpleActivities = utils.getNotValidActivities();
        plan = ExecutionPlan.fromActivities(listSimpleActivities);
    }

}