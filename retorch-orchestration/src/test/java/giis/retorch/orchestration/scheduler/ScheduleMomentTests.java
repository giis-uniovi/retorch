/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.scheduler;

import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TJob;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedList;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ScheduleMomentTests {

    @Test
    public void testScheduleMomentConsumesOneInstancePerResource() {
        Resource a = new Resource("a");
        Resource b = new Resource("b");
        ScheduleMoment moment = new ScheduleMoment(new LinkedList<>(Arrays.asList(a, a, b)));
        assertTrue(moment.addTJob(new TJob("one", 0, Collections.singletonList(a))));
        assertEquals(Arrays.asList(a, b), moment.getResourcesAvailable());
        assertTrue(moment.addTJob(new TJob("two", 0, Arrays.asList(a, b))));
        assertTrue(moment.getResourcesAvailable().isEmpty());
        assertFalse(moment.addTJob(new TJob("three", 0, Collections.singletonList(a))));
    }
}
