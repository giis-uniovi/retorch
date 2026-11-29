/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import static giis.retorch.profiling.usageprofile.TestFixtures.DATA;
import static giis.retorch.profiling.usageprofile.TestFixtures.MAPPER;
import static giis.retorch.profiling.usageprofile.TestFixtures.NO_BROWSERS;
import static giis.retorch.profiling.usageprofile.TestFixtures.embeddedJson;
import static giis.retorch.profiling.usageprofile.TestFixtures.html;
import static giis.retorch.profiling.usageprofile.TestFixtures.set;
import static giis.retorch.profiling.usageprofile.TestFixtures.smallCatalogBuilder;
import static giis.retorch.profiling.usageprofile.TestFixtures.vm;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import giis.retorch.profiling.Base;
import giis.retorch.profiling.usageprofile.cost.CostCalculator;
import giis.retorch.profiling.usageprofile.dto.cost.CostReportDTO;
import giis.retorch.profiling.usageprofile.dto.cost.ReservationOptionDTO;
import giis.retorch.profiling.usageprofile.dto.plan.ExecutionGraphDTO;
import giis.retorch.profiling.usageprofile.dto.report.SutInfoDTO;
import giis.retorch.profiling.usageprofile.measurement.ExecutionMeasurements;
import giis.retorch.profiling.usageprofile.plan.ExecutionGraphBuilder;
import giis.retorch.profiling.usageprofile.plan.ExecutionPlanReader;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;

/**
 * Safety net of the refactoring: the JSON embedded in the generated page (cost alternatives, timeline, graph, SUT) for fixed
 * inputs, prices and SUT, compared with the expected files {@code bmk/page-<case>.json}.
 */
public class PageJsonBenchmarkTests extends Base {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** Fixed catalog with every kind of alternative: VM with reservations, container, storage and browser service. */
    private static PriceCatalog catalog() {
        PriceCatalog.VmOffer withReservations = vm("P", "big", 4, 8, 3.6).withReservations(Arrays.asList(
                new ReservationOptionDTO(1, ReservationOptionDTO.Payment.NO_UPFRONT, 2.5),
                ReservationOptionDTO.allUpfront(3, 40000)));
        return smallCatalogBuilder()
                .replaceVms(Collections.singletonList(withReservations))
                .addBrowser(new PriceCatalog.BrowserRate("P", "r1", "BrowserFarm", "Chrome", 0.005))
                .build();
    }

    private void check(String name, String usage, boolean withPlan, boolean withContainers, Set<String> browserTjobs)
            throws IOException {
        ExecutionMeasurements m = ExecutionMeasurements.read(Paths.get(DATA + usage));
        PriceCatalog catalog = catalog();
        CostReportDTO report = new CostCalculator().calculate(m.toTimeline(), catalog,
                browserTjobs == null ? NO_BROWSERS : browserTjobs);
        ExecutionGraphDTO graph = null;
        if (withPlan) {
            graph = withContainers
                    ? ExecutionGraphBuilder.build(ExecutionPlanReader.read(Paths.get(DATA + "executionplan.json")),
                            m.tjobMetrics(m.toTimeline()), m.containerUsage())
                    : ExecutionGraphBuilder.build(ExecutionPlanReader.read(Paths.get(DATA + "executionplan.json")),
                            m.tjobMetrics(m.toTimeline()), java.util.Collections.<String, java.util.List<giis.retorch.profiling.usageprofile.dto.measurement.ContainerUsageDTO>>emptyMap());
        }
        Path out = tmp.getRoot().toPath().resolve(name + ".html");
        new UsageProfileGenerator().generate("Plan", m.toTimeline(), report, catalog, graph,
                new SutInfoDTO("sut", "https://github.com/o/sut", "main"), null, out);
        String json = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(embeddedJson(html(out)));
        assertBenchmark("page-" + name + ".json", json + "\n");
    }

    @Test
    public void testUsageWithPlan() throws IOException {
        check("usage", "usage.csv", true, false, null);
    }

    @Test
    public void testContainersWithPlan() throws IOException {
        check("containers", "usage-containers.csv", true, true, null);
    }

    @Test
    public void testBrowsersWithBrowserTjobs() throws IOException {
        check("browsers", "usage-browsers.csv", false, false, set("tjoba"));
    }

    @Test
    public void testRealRunWithoutPlan() throws IOException {
        check("real-run", "real-run.csv", false, false, null);
    }
}
