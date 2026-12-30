/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.plan;

import giis.retorch.profiling.shared.ProfilingException;
import giis.retorch.profiling.usageprofile.dto.plan.ExecutionGraphDTO;
import giis.retorch.profiling.usageprofile.dto.plan.GraphNodeDTO;
import org.junit.Test;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static giis.retorch.profiling.Base.*;

public class ExecutionPlanTests {

    @Test
    public void testExecutionPlanIsReadAndAMissingFileIsNoPlan() throws IOException {
        ExecutionPlan executionPlan = executionPlan();
        assertTrue(executionPlan.isPresent());
        List<PlanNode> plan = executionPlan.nodes();
        assertEquals(3, plan.size());
        assertEquals("tjobb", plan.get(1).id);
        assertEquals(1, plan.get(1).stage);
        assertEquals(Arrays.asList("executor", "browser"), plan.get(1).resources);
        assertEquals(Arrays.asList("CartTest#addItem"), plan.get(1).tests);
        assertEquals(Arrays.asList("tjoba"), plan.get(1).predecessors);
        assertTrue(plan.get(2).tests.isEmpty());

        for (ExecutionPlan none : Arrays.asList(ExecutionPlanReader.read(null),
                ExecutionPlanReader.read(Paths.get(TEST_PATH_INPUT + "does-not-exist.json")))) {
            assertFalse(none.isPresent());
            assertTrue(none.nodes().isEmpty());
        }
    }

    @Test
    public void testBrowserTjobsUseThePatternCaseInsensitively() {
        ExecutionPlan plan = ExecutionPlan.of(Arrays.asList(
                new PlanNode("a", 0, Arrays.asList("executor"), null, null),
                new PlanNode("b", 0, Arrays.asList("executor", "Browser-Chrome"), null, null),
                new PlanNode("c", 0, Arrays.asList("Selenium-Hub"), null, null)));
        assertEquals(set("b"), plan.browserTjobs("browser"));
        assertEquals("the pattern is a regular expression", set("b", "c"), plan.browserTjobs("browser|SELENIUM"));
        ProfilingException e = assertThrows(ProfilingException.class, () -> plan.browserTjobs("("));
        assertTrue(e.getMessage(), e.getMessage().startsWith("The browser resource pattern is not a valid regular expression: ("));
    }

    @Test
    public void testGraphMergesPlanAndMeasurementsAndKeepsNullsForUnmeasuredTJobs() throws IOException {
        ExecutionGraphDTO graph = graph(executionPlan(), measurements());
        assertEquals(3, graph.nodes.size());
        GraphNodeDTO b = graph.nodes.get(1);
        assertEquals("tjobb", b.id);
        assertEquals(20.0, b.execSec, 1e-9);
        assertEquals(Arrays.asList("tjoba"), b.predecessors);
        assertTrue("the usage file has no container rows", b.containers.isEmpty());
        GraphNodeDTO gate = graph.nodes.get(2);
        for (Double measured : new Double[]{gate.startSec, gate.setupSec, gate.execSec, gate.teardownSec, gate.peakCpu, gate.peakMemGb}) {
            assertNull(measured);
        }
        assertTrue(gate.containers.isEmpty());
    }
}
