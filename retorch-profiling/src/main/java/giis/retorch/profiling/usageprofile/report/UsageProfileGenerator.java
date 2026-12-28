/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.usageprofile.dto.cost.CostReportDTO;
import giis.retorch.profiling.usageprofile.dto.plan.ExecutionGraphDTO;
import giis.retorch.profiling.usageprofile.dto.report.SutInfoDTO;
import giis.retorch.profiling.usageprofile.dto.report.UsageProfileDTO;
import giis.retorch.profiling.usageprofile.measurement.Timeline;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes the interactive usage profile: a single self-contained HTML file (data and Apache ECharts are inlined, so
 * it opens offline from any browser) with the measured usage and the cost of every deployment alternative.
 */
public class UsageProfileGenerator {

    /**
     * Builds the data of the page.
     *
     * @param planName name shown in the usage profile title
     * @param timeline measured usage of the execution (sampled to at most 600 points)
     * @param report   cost of every alternative for that execution
     * @param catalog  prices used (only its date is shown)
     * @param graph    execution graph of the TJobs, or null when there is no execution plan
     * @param sut      SUT and branch shown in the header ({@link SutInfoDTO#none()} when unknown)
     */
    public static UsageProfileDTO data(String planName, Timeline timeline, CostReportDTO report, PriceCatalog catalog,
                                       ExecutionGraphDTO graph, SutInfoDTO sut) {
        return new UsageProfileDTO(planName, catalog.fetchedAtEpochMs, report, TimelineSampler.sample(timeline), graph, sut);
    }

    /**
     * Writes the page.
     *
     * @param data       what the page shows
     * @param appIconSvg the text of the logo of the application under test (an SVG already read and validated by
     *                   {@link AppIcon}), or null/blank for no logo; it goes in the icons block, never in the data
     * @param output     file to write, e.g. {@code usageprofile.html}
     */
    public void generate(UsageProfileDTO data, String appIconSvg, Path output) throws IOException {
        String html = UsageProfilePage.render(data, appIconSvg);
        if (output.getParent() != null) {
            Files.createDirectories(output.getParent());
        }
        Files.write(output, html.getBytes(StandardCharsets.UTF_8));
    }

}
