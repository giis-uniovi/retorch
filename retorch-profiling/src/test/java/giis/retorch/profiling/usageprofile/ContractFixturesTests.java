/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile;

import com.fasterxml.jackson.databind.JsonNode;
import giis.retorch.profiling.usageprofile.measurement.ExecutionMeasurements;
import giis.retorch.profiling.usageprofile.measurement.TJobMetrics;
import giis.retorch.profiling.usageprofile.plan.ExecutionPlan;
import giis.retorch.profiling.usageprofile.plan.ExecutionPlanReader;
import giis.retorch.profiling.usageprofile.plan.PlanNode;

import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static giis.retorch.profiling.Base.MAPPER;
import static giis.retorch.profiling.Base.fixture;
import static giis.retorch.profiling.Base.names;
import static giis.retorch.profiling.Base.set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The profiling side of the two contracts shared with the orchestration module: the execution plan written by the
 * orchestrator ({@code .retorch/executionplan.json}) and the usage file written by {@code resourcemonitor.sh export}. The
 * fixtures under {@code src/test/resources/contract} are the agreed examples (see the spec); the orchestration tests check
 * that its writers produce exactly the same fields and columns.
 */
public class ContractFixturesTests {

    @Test
    public void testThePlanFixtureHasExactlyTheFieldsTheReaderExpects() throws Exception {
        JsonNode plan = MAPPER.readTree(fixture("executionplan.json").toFile());
        assertEquals(set("tjobs"), names(plan));
        assertTrue(plan.get("tjobs").size() > 0);
        for (JsonNode node : plan.get("tjobs")) {
            assertEquals(new HashSet<>(ExecutionPlanReader.NODE_FIELDS), names(node));
        }
    }

    @Test
    public void testThePlanFixtureAndTheUsageFixtureDescribeTheSameTJobs() throws Exception {
        ExecutionPlan plan = ExecutionPlanReader.read(fixture("executionplan.json"));
        Set<String> jobsWithTests = new HashSet<>();
        for (PlanNode node : plan.nodes()) {
            if (!node.tests.isEmpty()) {
                jobsWithTests.add(node.id);
            }
        }
        ExecutionMeasurements usage = ExecutionMeasurements.read(fixture("usage.csv"));
        Map<String, TJobMetrics> metrics = usage.tjobMetrics(usage.toTimeline());

        assertEquals(jobsWithTests, metrics.keySet());
        assertEquals(jobsWithTests, usage.containerUsage().keySet());
        assertEquals(Collections.singleton("tjobb"), plan.browserTjobs("browser"));
        assertEquals(20, metrics.get("tjobb").execSec, 0.0);
    }
}
