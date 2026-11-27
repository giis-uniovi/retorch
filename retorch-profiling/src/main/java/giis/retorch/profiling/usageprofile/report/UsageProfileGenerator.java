/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.shared.JsonUtil;
import giis.retorch.profiling.shared.ResourceUtil;
import giis.retorch.profiling.usageprofile.dto.cost.AlternativeDTO;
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
import java.util.Set;
import java.util.TreeSet;

import static giis.retorch.profiling.usageprofile.report.PageResources.DIR;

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
        // the JSON goes last: it is user data and must never be scanned for placeholders
        String html = ResourceUtil.read(DIR + "usageprofile.html")
                .replace("/*CSS*/", ResourceUtil.read(DIR + "usageprofile.css"))
                .replace("<!--HEADER_LOGO_SVG-->", ResourceUtil.read(DIR + "giis-logo.svg"))
                .replace("<!--FOOTER_SVG-->", ResourceUtil.read(DIR + "giis-footer.svg"))
                .replace("/*FAVICON*/", PageResources.favicon())
                .replace("/*ECHARTS*/", PageResources.inlineScript(ResourceUtil.read(DIR + "echarts.min.js")))
                .replace("/*APP*/", PageResources.inlineScript(PageResources.appScript()))
                .replace("/*I18N*/", PageResources.translations().replace("</", "<\\/"))
                .replace("/*ICONS*/", PageResources.icons(valuesOf(data, false), valuesOf(data, true), appIconSvg).replace("</", "<\\/"))
                .replace("/*DATA*/", toJson(data).replace("</", "<\\/"));
        if (output.getParent() != null) {
            Files.createDirectories(output.getParent());
        }
        Files.write(output, html.getBytes(StandardCharsets.UTF_8));
    }

    /** The values of the alternatives (their providers or their kinds), sorted. */
    private static Set<String> valuesOf(UsageProfileDTO data, boolean kinds) {
        Set<String> values = new TreeSet<>();
        for (AlternativeDTO alternative : data.alternatives) {
            values.add(kinds ? alternative.kind.name() : alternative.provider);
        }
        return values;
    }

    static String toJson(UsageProfileDTO data) throws IOException {
        return JsonUtil.mapper().writeValueAsString(data);
    }
}
