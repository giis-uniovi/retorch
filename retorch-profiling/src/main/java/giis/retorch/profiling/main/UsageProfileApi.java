/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.main;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.cost.CostReportDTO;
import giis.retorch.profiling.usageprofile.dto.plan.ExecutionGraphDTO;
import giis.retorch.profiling.usageprofile.dto.report.UsageProfileDTO;
import giis.retorch.profiling.usageprofile.cost.CostCalculator;
import giis.retorch.profiling.usageprofile.plan.ExecutionGraphBuilder;
import giis.retorch.profiling.usageprofile.measurement.ExecutionMeasurements;
import giis.retorch.profiling.usageprofile.plan.ExecutionPlan;
import giis.retorch.profiling.usageprofile.plan.ExecutionPlanReader;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import giis.retorch.profiling.usageprofile.measurement.Timeline;
import giis.retorch.profiling.usageprofile.report.AppIcon;
import giis.retorch.profiling.usageprofile.report.SutDetector;
import giis.retorch.profiling.usageprofile.report.UsageProfileGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * {@code UsageProfileApi} generates the usage profile of an execution: an interactive HTML usage profile with the
 * measured resource usage and the cost of every cloud deployment alternative. The entry point is
 * {@link #generate(UsageProfileRequest)}.
 */
public class UsageProfileApi {

    private static final Logger log = LoggerFactory.getLogger(UsageProfileApi.class);

    /**
     * Generates the usage profile from the usage file exported by the orchestration scripts of one execution
     * ({@code resourcemonitor.sh export}), with the prices and the optional execution plan of the request.
     */
    public void generate(UsageProfileRequest request) throws IOException {
        Path out = Paths.get(request.outputHtml());
        PriceCatalog catalog = request.catalog() != null ? request.catalog() : request.priceSource().load();
        ExecutionMeasurements measurements = ExecutionMeasurements.read(Paths.get(request.usageCsv()));
        Timeline timeline = measurements.toTimeline();
        ExecutionPlan plan = readPlan(request.executionPlanJson());
        CostReportDTO report = new CostCalculator().calculate(timeline, catalog,
                plan.browserTjobs(request.browserResourcePattern()));
        ExecutionGraphDTO graph = plan.isPresent()
                ? ExecutionGraphBuilder.build(plan, measurements.tjobMetrics(timeline), measurements.containerUsage())
                : null;
        UsageProfileDTO data = UsageProfileGenerator.data(request.planName(), timeline, report, catalog, graph, SutDetector.detect());
        new UsageProfileGenerator().generate(data,
                request.appIcon() != null ? AppIcon.read(request.appIcon()) : AppIcon.detectAndRead(), out);
        log.info("Usage profile written to {}", out);
    }

    /** The plan of the file, or {@link ExecutionPlan#none()} (no graph) if none was given or it does not exist. */
    private static ExecutionPlan readPlan(String executionPlanJson) throws IOException {
        ExecutionPlan plan = ExecutionPlanReader.read(
                ProfilingUtil.isBlank(executionPlanJson) ? null : Paths.get(executionPlanJson.trim()));
        if (!plan.isPresent()) {
            log.info("No execution plan file, the usage profile will not include the execution graph");
        }
        return plan;
    }
}
