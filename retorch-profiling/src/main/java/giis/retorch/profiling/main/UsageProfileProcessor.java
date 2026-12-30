/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.main;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.cost.CostCalculator;
import giis.retorch.profiling.usageprofile.dto.cost.CostReportDTO;
import giis.retorch.profiling.usageprofile.dto.plan.ExecutionGraphDTO;
import giis.retorch.profiling.usageprofile.dto.report.UsageProfileDTO;
import giis.retorch.profiling.usageprofile.measurement.ExecutionMeasurements;
import giis.retorch.profiling.usageprofile.measurement.Timeline;
import giis.retorch.profiling.usageprofile.plan.ExecutionGraphBuilder;
import giis.retorch.profiling.usageprofile.plan.ExecutionPlan;
import giis.retorch.profiling.usageprofile.plan.ExecutionPlanReader;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import giis.retorch.profiling.usageprofile.report.AppIcon;
import giis.retorch.profiling.usageprofile.report.SutDetector;
import giis.retorch.profiling.usageprofile.report.UsageProfileGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Map;

/** Runs the measurements, pricing and report pipeline for one execution. */
final class UsageProfileProcessor {
	private static final Logger log = LoggerFactory.getLogger(UsageProfileProcessor.class);

	/** Resolves the selected prices when the report is generated. */
	@FunctionalInterface
	interface IPriceLoader {
		PriceCatalog load() throws IOException;
	}

	static final class Options {
		String planName;
		String usageCsv;
		IPriceLoader prices;
		String executionPlanJson;
		String browserResourcePattern = UsageProfileApi.DEFAULT_BROWSER_RESOURCES;
		Path appIcon;
		Map<String, String> environment = Collections.emptyMap();
	}

	private final Options config;

	UsageProfileProcessor(Options config) {
		this.config = config;
	}

	void generate(Path output) throws IOException {
		PriceCatalog catalog = config.prices.load();
		ExecutionMeasurements measurements = ExecutionMeasurements.read(Paths.get(config.usageCsv));
		Timeline timeline = measurements.toTimeline();
		ExecutionPlan plan = readPlan();
		CostReportDTO report = new CostCalculator().calculate(timeline, catalog, plan.browserTjobs(config.browserResourcePattern));
		ExecutionGraphDTO graph = plan.isPresent()
				? ExecutionGraphBuilder.build(plan, measurements.tjobMetrics(timeline), measurements.containerUsage())
				: null;
		UsageProfileDTO data = UsageProfileGenerator.data(config.planName, timeline, report, catalog, graph,
				SutDetector.detect(config.environment));
		Path icon = config.appIcon == null ? AppIcon.detect(config.environment) : config.appIcon;
		new UsageProfileGenerator().generate(data, AppIcon.read(icon), output);
		log.info("Usage profile written to {}", output);
	}

	private ExecutionPlan readPlan() throws IOException {
		Path path = ProfilingUtil.isBlank(config.executionPlanJson) ? null : Paths.get(config.executionPlanJson.trim());
		ExecutionPlan plan = ExecutionPlanReader.read(path);
		if (!plan.isPresent()) {
			log.info("No execution plan file, the usage profile will not include the execution graph");
		}
		return plan;
	}
}
