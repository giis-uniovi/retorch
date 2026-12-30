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
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Path;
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

    @Rule
    public final TemporaryFolder tmp = new TemporaryFolder();
    private Path workspace;
    private final OrchestratorUtils utils = new OrchestratorUtils();

    /** Renders the plan and writes the scripts and env files under the temporary workspace. */
    private String generate(ExecutionPlan plan) throws Exception {
        RetorchPaths paths = new RetorchPaths(workspace);
        return new OrchestrationWriter(paths).generate(plan, RetorchConfig.load(paths));
    }

    @Before
    public void setUp() throws IOException {
        workspace = WorkspaceSupport.withHooks(tmp);
    }

    @Test
    public void testUnitArchOrchValidComplexGraph() throws Exception {
        List<Activity> listComplexActivities = utils.getListComplexActivities();
        Activity last = listComplexActivities.get(10);
        last.addPredecessor(last.getListPredecessors().get(0)); // the scheduler can repeat a predecessor
        ExecutionPlan plan = ExecutionPlan.fromActivities(listComplexActivities);

        utils.compareOutputToFile(EXPECTED_OUTPUT_PATH + "/outputTestUnitArchOrchValidComplexGraph", generate(plan));
        utils.checkTJobEnvFiles("", 10, workspace);
        assertEquals(Arrays.asList("0 tjoba []", "1 tjobb [tjoba]", "1 tjobc [tjoba]", "1 tjobd [tjoba]",
                "2 gatewayactivity [tjobb, tjobc, tjobd]", "3 tjobe [gatewayactivity]", "3 tjobf [gatewayactivity]",
                "4 tjobg [tjobe, tjobf]", "5 tjobh [tjobg]", "6 tjobi [tjobh]", "6 tjobj [tjobh]"),
                new ExecutionPlanWriter(new RetorchPaths(workspace)).toPlanFile(plan.getSortedActivities()).tjobs.stream()
                        .map(node -> node.stage + " " + node.id + " " + node.predecessors).collect(Collectors.toList()));
    }

    @Test
    public void testUnitArchOrchValidSimpleGraph() throws Exception {
        String expectedOutputPath = EXPECTED_OUTPUT_PATH + "/outputTestUnitArchOrchValidSimpleGraph";

        String executionPipeline = generate(ExecutionPlan.fromActivities(utils.getListSimpleActivities()));

        utils.compareOutputToFile(expectedOutputPath, executionPipeline);
        //Checking that the scripts were created correctly:
        utils.checkTJobEnvFiles("", 5, workspace);
        checkScriptsGenerated();
    }

    private void checkScriptsGenerated() throws IOException {
        String expOutputFolder = "src/test/resources/expected_out/scriptler/";
        String actualOutputFolder = workspace.resolve(".retorch/scripts").toString() + "/";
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
        String property = RetorchConfig.PROFILING_SYSTEM_PROPERTY;
        String originalProfiling = System.setProperty(property, "true");
        try {
            String executionPipeline = generate(ExecutionPlan.fromActivities(utils.getListSimpleActivities()));

            String expFolder = EXPECTED_OUTPUT_PATH + "/profiling/";
            String actualFolder = workspace.resolve(".retorch/scripts").toString() + "/";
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
            utils.compareFiles(expFolder + "executionplan.json", workspace.resolve(".retorch/executionplan.json").toString());
        } finally {
            if (originalProfiling == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, originalProfiling);
            }
        }
    }

    @Test
    public void testSystemNameIsASafeTokenInTheUsageFileHelper() throws Exception {
        ExecutionPlan plan = ExecutionPlan.fromActivities(utils.getListSimpleActivities());
        RetorchPaths paths = new RetorchPaths(workspace);
        RetorchConfig config = RetorchConfig.load(paths).withProfiling(true);
        new OrchestrationWriter(paths).generate(plan, config, "Pet Clinic'; rm -rf /; echo '");
        String helper = GenericUtils.read(workspace.resolve(".retorch/scripts/usagefile.sh"));
        assertTrue(helper, helper.contains("SUT_NAME_DEFAULT='Pet_Clinic___rm_-rf____echo__'"));
    }
}
