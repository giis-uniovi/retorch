/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.plan;

import giis.retorch.profiling.usageprofile.dto.plan.ExecutionGraphDTO;
import giis.retorch.profiling.usageprofile.dto.plan.GraphNodeDTO;
import giis.retorch.profiling.usageprofile.measurement.ExecutionMeasurements;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static giis.retorch.profiling.Base.*;

public class ExecutionPlanTests {

    @Test
    public void testExecutionPlanIsRead() throws IOException {
        ExecutionPlan executionPlan = ExecutionPlanReader.read(Paths.get(TEST_PATH_INPUT + "executionplan.json"));
        assertTrue(executionPlan.isPresent());
        List<PlanNode> plan = executionPlan.nodes();
        assertEquals(3, plan.size());
        assertEquals("tjobb", plan.get(1).id);
        assertEquals(1, plan.get(1).stage);
        assertEquals(Arrays.asList("executor", "browser"), plan.get(1).resources);
        assertEquals(Arrays.asList("CartTest#addItem"), plan.get(1).tests);
        assertEquals(Arrays.asList("tjoba"), plan.get(1).predecessors);
        assertTrue(plan.get(2).tests.isEmpty());
    }

    @Test
    public void testMissingFileOrNoPathIsNoPlanButAnEmptyPlanIsPresent() throws IOException {
        assertFalse(ExecutionPlanReader.read(null).isPresent());
        assertFalse(ExecutionPlanReader.read(Paths.get(TEST_PATH_INPUT + "does-not-exist.json")).isPresent());
        assertFalse(ExecutionPlan.none().isPresent());
        assertTrue(ExecutionPlan.none().nodes().isEmpty());
        assertTrue(ExecutionPlan.of(new ArrayList<PlanNode>()).isPresent());
    }

    @Test
    public void testPlanNodeIsImmutableAndMissingListsAreEmpty() {
        PlanNode node = new PlanNode("a", 2, null, null, Arrays.asList("b"));
        assertTrue(node.resources.isEmpty());
        assertTrue(node.tests.isEmpty());
        try {
            node.predecessors.add("c");
            fail("the lists of a plan node must not be modifiable");
        } catch (UnsupportedOperationException expected) {
            assertEquals(Arrays.asList("b"), node.predecessors);
        }
    }

    @Test
    public void testBrowserTjobsUseThePatternCaseInsensitively() {
        ExecutionPlan plan = ExecutionPlan.of(Arrays.asList(
                new PlanNode("a", 0, Arrays.asList("executor"), null, null),
                new PlanNode("b", 0, Arrays.asList("executor", "Browser-Chrome"), null, null),
                new PlanNode("c", 0, Arrays.asList("Selenium-Hub"), null, null)));
        assertEquals(1, plan.browserTjobs("browser").size());
        assertTrue(plan.browserTjobs("browser").contains("b"));
        assertTrue(plan.browserTjobs("SELENIUM").contains("c"));
        assertEquals("the pattern is a regular expression", plan.browserTjobs("browser|selenium"),
                new java.util.HashSet<>(java.util.Arrays.asList("b", "c")));
        org.junit.Assert.assertThrows(giis.retorch.profiling.shared.ProfilingException.class, () -> plan.browserTjobs("("));
        assertTrue(ExecutionPlan.none().browserTjobs("browser").isEmpty());
    }

    @Test
    public void testGraphMergesPlanAndMeasurementsAndKeepsNullsForUnmeasuredTJobs() throws IOException {
        ExecutionMeasurements m = ExecutionMeasurements.read(Paths.get(TEST_PATH_INPUT + "usage.csv"));
        ExecutionGraphDTO graph = ExecutionGraphBuilder.build(
                ExecutionPlanReader.read(Paths.get(TEST_PATH_INPUT + "executionplan.json")), m.tjobMetrics(m.toTimeline()), m.containerUsage());
        assertEquals(3, graph.nodes.size());
        GraphNodeDTO b = graph.nodes.get(1);
        assertEquals("tjobb", b.id);
        assertEquals(20.0, b.execSec, 1e-9);
        assertEquals(Arrays.asList("tjoba"), b.predecessors);
        GraphNodeDTO gate = graph.nodes.get(2);
        assertEquals(null, gate.startSec);
        assertEquals(null, gate.setupSec);
        assertEquals(null, gate.peakCpu);
        assertEquals(null, gate.peakMemGb);
    }

    @Test
    public void testOldFileWithoutContainerRowsHasNoContainers() throws IOException {
        ExecutionMeasurements m = ExecutionMeasurements.read(Paths.get(TEST_PATH_INPUT + "usage.csv"));
        assertTrue(m.containerUsage().isEmpty());
        ExecutionGraphDTO graph = ExecutionGraphBuilder.build(ExecutionPlanReader.read(Paths.get(TEST_PATH_INPUT + "executionplan.json")),
                m.tjobMetrics(m.toTimeline()), m.containerUsage());
        for (GraphNodeDTO n : graph.nodes) {
            assertTrue(n.containers.isEmpty());
        }
    }
}
