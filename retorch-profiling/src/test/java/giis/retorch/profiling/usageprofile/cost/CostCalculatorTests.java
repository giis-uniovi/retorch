/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.cost;

import giis.retorch.profiling.usageprofile.dto.cost.AlternativeKind;
import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import giis.retorch.profiling.usageprofile.dto.cost.AlternativeDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostItemDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostReportDTO;
import giis.retorch.profiling.usageprofile.measurement.Load;
import giis.retorch.profiling.usageprofile.measurement.Slice;
import giis.retorch.profiling.usageprofile.measurement.Timeline;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static giis.retorch.profiling.Base.*;

public class CostCalculatorTests {

    @Test
    public void testChargesKeepFirstOccurrenceOrderAndPublishedValues() {
        CostAccumulator costs = new CostAccumulator();
        costs.add(CostObject.COMPUTE, "a", Phase.TJOB_SETUP, 0.125);
        costs.add(CostObject.STORAGE, "a", Phase.TJOB_SETUP, 2);
        costs.add(CostObject.COMPUTE, "b", Phase.TJOB_SETUP, 3);
        costs.add(CostObject.COMPUTE, "a", Phase.TJOB_TESTEXEC, 4);
        List<CostItemDTO> first = costs.items();
        costs.add(CostObject.COMPUTE, "a", Phase.TJOB_SETUP, 0.25);
        costs.add(CostObject.STORAGE, "a", Phase.TJOB_SETUP, 0.5);
        assertEquals(0.125, first.get(0).cost, 0);
        assertEquals(Arrays.asList(0.375, 2.5, 3.0, 4.0),
                costs.items().stream().map(item -> item.cost).collect(Collectors.toList()));
    }

    @Test
    public void testInjectedStrategiesReceiveImmutableSnapshots() throws IOException {
        List<IAlternativeCost> strategies = new ArrayList<>();
        List<List<AlternativeDTO>> snapshots = new ArrayList<>();
        AlternativeDTO first = new AlternativeDTO("first", "P", AlternativeKind.VM, "first", "r1", 0,
                Collections.emptyList());
        AlternativeDTO second = new AlternativeDTO("second", "P", AlternativeKind.VM, "second", "r1", 0,
                Collections.emptyList());
        strategies.add((context, existing) -> {
            snapshots.add(existing);
            return Collections.singletonList(first);
        });
        strategies.add((context, existing) -> {
            snapshots.add(existing);
            try {
                existing.clear();
                fail("Previous alternatives must be immutable");
            } catch (UnsupportedOperationException expected) {
                assertEquals(Collections.singletonList(first), existing);
            }
            return Collections.singletonList(second);
        });
        CostCalculator calculator = new CostCalculator(strategies);
        strategies.clear();
        CostReportDTO report = calculator.calculate(timeline(), PriceCatalog.builder().build(), NO_BROWSERS);

        assertEquals(Arrays.asList(first, second), report.alternatives);
        assertTrue(snapshots.get(0).isEmpty());
        assertEquals(Collections.singletonList(first), snapshots.get(1));
    }

    /** The three cheapest shapes that hold the peak (1.5 vCPU, 1.5 GB) of each region, with its cheapest storage. */
    @Test
    public void testVmCostIsFullyDistributedAndShowsOversubscription() throws IOException {
        PriceCatalog catalog = PriceCatalog.builder()
                .addVm(vm("P", "low memory", 8, 1, 0.1)).addVm(vm("P", "low cpu", 1, 8, 0.1))
                .addVm(vm("P", "huge", 16, 64, 9)).addVm(vm("P", "big", 4, 8, 3.6))
                .addVm(vm("P", "dearer", 2, 2, 2.7)).addVm(vm("P", "small", 2, 2, 1.8))
                .addVm(vm("P", "exact", 1.5, 1.5, 0.9)).addVm(vm("Q", "tiny", 1, 1, 0.5))
                .addStorage(new PriceCatalog.StorageRate("P", "r1", "dearer", 0.2))
                .addStorage(new PriceCatalog.StorageRate("P", "r1", "ssd", 0.1))
                .addStorage(new PriceCatalog.StorageRate("P", "r1", "dearest", 0.3))
                .addStorage(new PriceCatalog.StorageRate("P", "r2", "other region", 0.01))
                .addStorage(new PriceCatalog.StorageRate("Q", "r1", "other provider", 0.01))
                .addWarning("Azure prices not available").build();

        CostReportDTO report = new CostCalculator().calculate(timeline(), catalog, NO_BROWSERS);

        assertEquals(Arrays.asList("exact (1.5 vCPU, 1.5 GB)", "small (2 vCPU, 2 GB)", "big (4 vCPU, 8 GB)"),
                report.alternatives.stream().map(a -> a.label).collect(Collectors.toList()));
        assertEquals(Arrays.asList("Azure prices not available", "No Q VM in r1 is large enough for the peak usage (1.5 vCPU, 1.5 GB)"), report.warnings);
        AlternativeDTO small = report.alternatives.get(1);
        double expectedVm = 81 * 1.8 / 3600.0;
        double expectedDisk = 0.1 * 1 / (30.0 * 86400) * 81;
        assertEquals(expectedVm + expectedDisk, small.total, 1e-9);
        double coiCompute = 0;
        double idleCompute = 0;
        for (CostItemDTO i : small.items) {
            if (i.object == CostObject.COMPUTE && VmCost.COI.equals(i.tjob)) coiCompute += i.cost;
            if (i.object == CostObject.COMPUTE && i.phase == Phase.OVERSUBSCRIPTION) idleCompute += i.cost;
        }
        assertEquals(21 * 1.8 / 3600.0, coiCompute, 1e-9); // 10 s of COI set-up and 11 s of COI tear-down
        assertTrue(idleCompute > 0);
        assertTrue(hasItem(small, CostObject.COMPUTE, "tjoba", Phase.TJOB_TESTEXEC));
        assertTrue(hasItem(small, CostObject.STORAGE, "tjoba", Phase.TJOB_TESTEXEC));
    }

    @Test
    public void testContainerCostIsPayPerUse() throws IOException {
        // 1 USD per vCPU-second makes the expectation easy to compute
        PriceCatalog catalog = PriceCatalog.builder()
                .addContainer(new PriceCatalog.ContainerRate("P", "r1", "Serverless", 3600, 0)).build();

        AlternativeDTO alt = new CostCalculator().calculate(timeline(), catalog, NO_BROWSERS).alternatives.get(0);

        // vCPU-seconds: tjoba uses 1 vCPU for the 10+40+10... the samples hold between 12 s and 70 s
        double cpuSeconds = 0;
        Timeline t = timeline();
        for (Slice s : t.slices) {
            for (Load l : s.loads) cpuSeconds += l.cpu;
        }
        assertEquals(cpuSeconds, alt.total, 1e-6);
        for (CostItemDTO i : alt.items) {
            assertFalse(i.phase == Phase.OVERSUBSCRIPTION);
            assertFalse(VmCost.COI.equals(i.tjob));
        }
    }

    @Test
    public void testBrowserServiceAddsBrowserMinutesToTheCheapestAlternative() throws IOException {
        PriceCatalog catalog = smallCatalogBuilder()
                .addBrowser(new PriceCatalog.BrowserRate("AWS", "us-west-2", "AWS Device Farm", "Chrome", 0.6)).build();
        CostReportDTO plain = new CostCalculator().calculate(timeline(), catalog, NO_BROWSERS);
        AlternativeDTO cheapest = plain.alternatives.get(0);

        CostReportDTO report = new CostCalculator().calculate(timeline(), catalog, set("TJOBA"));
        AlternativeDTO service = null;
        for (AlternativeDTO a : report.alternatives) {
            if (a.kind == AlternativeKind.BROWSER_SERVICE) {
                service = a;
            }
        }
        assertNotNull(service);
        assertEquals("AWS Device Farm", service.provider);
        assertTrue(service.label.startsWith("Chrome + "));
        double browser = 0;
        for (CostItemDTO item : service.items) {
            if (item.object == CostObject.BROWSER) {
                assertEquals("tjoba", item.tjob);
                assertEquals(Phase.TJOB_TESTEXEC, item.phase);
                browser += item.cost;
            }
        }
        // tjoba runs its tests during 40 s, at 0.6 USD per minute
        assertEquals(0.4, browser, 0.03);
        assertEquals(cheapest.total + browser, service.total, 1e-9);
        assertEquals(plain.alternatives.size() + 1, report.alternatives.size());

        CostReportDTO noBrowsers = new CostCalculator().calculate(timeline(), catalog, new HashSet<String>());
        assertEquals(plain.alternatives.size(), noBrowsers.alternatives.size());
        assertTrue(noBrowsers.warnings.toString().contains("Browser services not calculated"));

        PriceCatalog onlyBrowsers = PriceCatalog.builder()
                .addBrowser(new PriceCatalog.BrowserRate("AWS", "us-west-2", "AWS Device Farm", "Chrome", 0.6)).build();
        assertTrue(new CostCalculator().calculate(timeline(), onlyBrowsers, set("tjoba")).alternatives.isEmpty());
    }
}
