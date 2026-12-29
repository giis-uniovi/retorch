/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.model.ExecutionPlan;
import giis.retorch.orchestration.orchestrator.ExecutionPlanWriter;
import giis.retorch.orchestration.orchestrator.OrchestrationWriter;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * {@code JenkinsOrchestratorTests} class provides the tests that validates the generation of scripting code and
 * the different scripts of the {@code OrchestrationWriter} component.
 */
public class JenkinsOrchestratorTests {

    private static final String EXPECTED_OUTPUT_PATH = "src/test/resources/expected_out/";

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
    public void testUnitArchOrchValidComplexGraph() throws Exception {
        List<Activity> listComplexActivities = utils.getListComplexActivities();
        Activity last = listComplexActivities.get(10);
        last.addPredecessor(last.getListPredecessors().get(0)); // the scheduler can repeat a predecessor
        plan = ExecutionPlan.fromActivities(listComplexActivities);

        utils.compareOutputToFile(EXPECTED_OUTPUT_PATH + "/outputTestUnitArchOrchValidComplexGraph", generate(plan));
        utils.checkTJobEnvFiles("", 10);
        assertEquals(Arrays.asList("0 tjoba []", "1 tjobb [tjoba]", "1 tjobc [tjoba]", "1 tjobd [tjoba]",
                "2 gatewayactivity [tjobb, tjobc, tjobd]", "3 tjobe [gatewayactivity]", "3 tjobf [gatewayactivity]",
                "4 tjobg [tjobe, tjobf]", "5 tjobh [tjobg]", "6 tjobi [tjobh]", "6 tjobj [tjobh]"),
                new ExecutionPlanWriter(new RetorchPaths()).toPlanFile(plan.getSortedActivities()).tjobs.stream()
                        .map(node -> node.stage + " " + node.id + " " + node.predecessors).collect(Collectors.toList()));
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
    }
}
