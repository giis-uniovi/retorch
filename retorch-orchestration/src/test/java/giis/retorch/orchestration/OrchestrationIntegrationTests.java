/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.orchestration.classifier.RetorchClassifier;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.SystemUnderTest;
import giis.retorch.orchestration.model.TGroup;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.generator.OrchestrationGenerator;
import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.model.ExecutionPlan;
import giis.retorch.orchestration.orchestrator.OrchestrationWriter;
import giis.retorch.orchestration.scheduler.RetorchAggregator;
import giis.retorch.orchestration.scheduler.RetorchScheduler;
import org.junit.Before;
import org.junit.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static giis.retorch.orchestration.IntegrationUtils.testStringAgainstPath;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * {@code OrchestrationIntegrationTests}  class provides the integration test that departing from annotated test cases with
 * {@code AccessMode} and the ResourceConfiguration.json and CIConfiguration.json files, creates a Jenkinsfile.
 * The test method validates that the Jenkinsfile structure is as expected.
 */
public class OrchestrationIntegrationTests {

    protected static final String EXPECTED_OUTPUT_PATH = "src/test/resources/expected_out/";
    protected static final String OUTPUT_PATH_ENVFILES = ".retorch/envfiles/";
    private RetorchClassifier classifier;
    private IntegrationUtils utils;
    private static final Logger log = LoggerFactory.getLogger(OrchestrationIntegrationTests.class);

    @Before
    public void setUp() throws IOException {
        utils = new IntegrationUtils();
        classifier = new RetorchClassifier();
    }

    @Test
    public void testIntegrationRetorchArchitecture() throws Exception {
        String packageName = "giis.retorch.orchestration.testdata.integration";
        SystemUnderTest currentSystem = classifier.getSystemFromPackage("SyntheticIntegration", packageName);
        SystemUnderTest expectedSystem = utils.getExpectedSystemIntegration();
        assertEquals(expectedSystem.toString(), currentSystem.toString());
        RetorchAggregator aggregator = new RetorchAggregator(currentSystem);
        List<TGroup> tGroupsOutputAggregator = aggregator.generateTGroups();
        List<TGroup> expectedTGroups = utils.getListExpectedTGroups();
        assertTrue(tGroupsOutputAggregator.containsAll(expectedTGroups));
        RetorchScheduler scheduler = new RetorchScheduler(tGroupsOutputAggregator);
        List<Activity> listActivities = scheduler.generateActivities();
        List<Activity> listExpectedActivities =
                utils.getListExpectedActivities().stream().sorted(Comparator.comparing(Activity::toString)).collect(Collectors.toList());
        assertEquals(listExpectedActivities.toString(), listActivities.toString());
        RetorchPaths paths = new RetorchPaths();
        String executionPipeline = new OrchestrationWriter(paths).generate(
                ExecutionPlan.fromActivities("defaultName", listActivities), RetorchConfig.load(paths));
        testStringAgainstPath(EXPECTED_OUTPUT_PATH+"outputTestIntegration", executionPipeline);
        checkTJobEnvFiles(7);
    }

    @Test
    public void testNoStageUsesAResourceMoreTimesThanItsElasticity() throws Exception {
        ExecutionPlan plan = new OrchestrationGenerator().getExecutionPlan(
                "giis.retorch.orchestration.testdata.integration", "SyntheticIntegration");
        for (List<Activity> stage : plan.getSortedActivities().values()) {
            Map<String, Long> uses = stage.stream().flatMap(activity -> activity.getTJob().getListResourceClasses().stream())
                    .collect(Collectors.groupingBy(Resource::getResourceID, Collectors.counting()));
            stage.stream().flatMap(activity -> activity.getTJob().getListResourceClasses().stream())
                    .forEach(resource -> assertTrue(resource.getResourceID() + " in " + uses,
                            uses.get(resource.getResourceID()) <= resource.getElasticityModel().getElasticity()));
        }
    }

    public void checkTJobEnvFiles(int numberTJobs) throws IOException {
        String expectedOutput = EXPECTED_OUTPUT_PATH + "/orchestrationgenerator/";
        for (int i = 0; i < numberTJobs; i++) {
            String tjobEnvFile = "tjob" + (char) ('a' + (i % 26)) + ".env";
            log.debug("Checking TJob env file: {} ", tjobEnvFile);
            utils.compareFiles(expectedOutput + "int-" + tjobEnvFile, OUTPUT_PATH_ENVFILES + tjobEnvFile);
        }
    }

}