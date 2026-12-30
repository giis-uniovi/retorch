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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashMap;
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
        Map<String, Integer> stages = new HashMap<>();
        Set<String> jobsWithTests = new HashSet<>();
        for (PlanNode node : plan.nodes()) {
            stages.put(node.id, node.stage);
            if (!node.tests.isEmpty()) {
                jobsWithTests.add(node.id);
            }
        }
        ExecutionMeasurements usage = ExecutionMeasurements.read(fixture("usage.csv"));
        Map<String, TJobMetrics> metrics = usage.tjobMetrics(usage.toTimeline());

        assertEquals(jobsWithTests, metrics.keySet());
        assertEquals(set("tjoba", "tjobb"), jobsWithTests);
        assertEquals(Integer.valueOf(1), stages.get("gatewayactivity"));
        for (String row : Files.readAllLines(fixture("usage.csv"), StandardCharsets.UTF_8)) {
            String[] fields = row.split(";", -1);
            assertEquals(row, 12, fields.length);
            if ("phase".equals(fields[0]) && !"COI".equals(fields[1])) {
                assertEquals(row, stages.get(fields[1]), Integer.valueOf(fields[2]));
            }
        }
        for (PlanNode node : plan.nodes()) {
            assertEquals(node.id, "tjoba".equals(node.id) ? Collections.emptyList() : Collections.singletonList("tjoba"),
                    node.predecessors);
            for (String predecessor : node.predecessors) {
                assertTrue(stages.get(predecessor) < node.stage);
                if (!node.tests.isEmpty()) {
                    TJobMetrics previous = metrics.get(predecessor);
                    double end = previous.startSec + previous.setupSec + previous.execSec + previous.teardownSec;
                    assertTrue(end <= metrics.get(node.id).startSec);
                }
            }
        }
        assertEquals(10, metrics.get("tjoba").startSec, 0.0);
        assertEquals(40, metrics.get("tjoba").execSec, 0.0);
        assertEquals(70, metrics.get("tjobb").startSec, 0.0);
        for (TJobMetrics job : metrics.values()) {
            assertEquals(10, job.setupSec, 0.0);
            assertEquals(10, job.teardownSec, 0.0);
        }
        assertEquals(jobsWithTests, usage.containerUsage().keySet());
        assertEquals(Collections.singleton("tjobb"), plan.browserTjobs("browser"));
        assertEquals(20, metrics.get("tjobb").execSec, 0.0);
    }
}
