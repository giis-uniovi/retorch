/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.main;

import giis.retorch.profiling.shared.ProfilingException;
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
import giis.retorch.profiling.usageprofile.pricing.PriceSource;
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

/**
 * Fluent facade that generates the usage profile of an execution: an interactive HTML page with the measured resource usage
 * and the cost of every cloud deployment alternative.
 * <pre>
 * new UsageProfileApi("MyPlan", "usage.csv").setPrices(priceSource).setExecutionPlan(".retorch/executionplan.json")
 *         .generate("usageprofile.html");
 * </pre>
 * The library never reads system properties or the process environment: the caller passes them
 * ({@link #setEnvironment}); {@link UsageProfileMain} is the one that reads them.
 */
public class UsageProfileApi {

    /** System property with the text that marks a resource of the execution plan as a browser (read by {@link UsageProfileMain}). */
    public static final String BROWSER_RESOURCES_PROPERTY = "usageprofile-browser-resources";
    /** Default of {@link #BROWSER_RESOURCES_PROPERTY}. */
    public static final String DEFAULT_BROWSER_RESOURCES = "browser";
    /** System property with the path of an SVG logo of the application under test (read by {@link UsageProfileMain}). */
    public static final String APP_ICON_PROPERTY = "usageprofile-app-icon";

    private static final Logger log = LoggerFactory.getLogger(UsageProfileApi.class);

    private final String planName;
    private final String usageCsv;
    private PriceSource priceSource;
    private PriceCatalog catalog;
    private String executionPlanJson;
    private String browserResourcePattern = DEFAULT_BROWSER_RESOURCES;
    private Path appIcon;
    private Map<String, String> environment = Collections.emptyMap();

    /**
     * @param planName name shown in the usage profile
     * @param usageCsv single usage file exported by the orchestration scripts ({@code resourcemonitor.sh export})
     */
    public UsageProfileApi(String planName, String usageCsv) {
        this.planName = planName;
        this.usageCsv = usageCsv;
    }

    /** Fetch the prices of these regions (with their cache). The last of the two {@code setPrices} wins. */
    public UsageProfileApi setPrices(PriceSource source) {
        this.priceSource = source;
        this.catalog = null;
        return this;
    }

    /** Use these prices, e.g. loaded from a file or defined by the user. The last of the two {@code setPrices} wins. */
    public UsageProfileApi setPrices(PriceCatalog readyCatalog) {
        this.catalog = readyCatalog;
        this.priceSource = null;
        return this;
    }

    /** Path of {@code .retorch/executionplan.json}; optional: null, blank or a missing file means no execution graph. */
    public UsageProfileApi setExecutionPlan(String path) {
        this.executionPlanJson = path;
        return this;
    }

    /** Text (case-insensitive) a resource name contains to mark its TJob as one that uses a browser; blank means {@value #DEFAULT_BROWSER_RESOURCES}. */
    public UsageProfileApi setBrowserResourcePattern(String pattern) {
        this.browserResourcePattern = ProfilingUtil.isBlank(pattern) ? DEFAULT_BROWSER_RESOURCES : pattern.trim();
        return this;
    }

    /**
     * SVG logo of the application under test; null means "look for {@code .retorch/app-icon.svg} in the workspace of the
     * environment". A missing or invalid file means no logo.
     */
    public UsageProfileApi setAppIcon(Path file) {
        this.appIcon = file;
        return this;
    }

    /**
     * The environment variables ({@code GIT_URL}, {@code BRANCH_NAME}, {@code GIT_BRANCH}, {@code WORKSPACE}) used to detect the
     * system under test and the workspace of the logo. The default is an empty map (the library does not read the process
     * environment): the git metadata of the current directory is then used.
     */
    public UsageProfileApi setEnvironment(Map<String, String> env) {
        this.environment = env == null ? Collections.<String, String>emptyMap() : env;
        return this;
    }

    /**
     * Writes the usage profile.
     *
     * @param outputHtml the file to write
     * @throws ProfilingException if there are no prices or a file cannot be read or written
     */
    public void generate(String outputHtml) {
        if (priceSource == null && catalog == null) {
            throw new ProfilingException("The usage profile needs prices: a PriceSource or a PriceCatalog");
        }
        Path out = Paths.get(outputHtml);
        try {
            PriceCatalog prices = catalog != null ? catalog : priceSource.load();
            ExecutionMeasurements measurements = ExecutionMeasurements.read(Paths.get(usageCsv));
            Timeline timeline = measurements.toTimeline();
            ExecutionPlan plan = readPlan();
            CostReportDTO report = new CostCalculator().calculate(timeline, prices, plan.browserTjobs(browserResourcePattern));
            ExecutionGraphDTO graph = plan.isPresent()
                    ? ExecutionGraphBuilder.build(plan, measurements.tjobMetrics(timeline), measurements.containerUsage())
                    : null;
            UsageProfileDTO data = UsageProfileGenerator.data(planName, timeline, report, prices, graph, SutDetector.detect(environment));
            new UsageProfileGenerator().generate(data,
                    appIcon != null ? AppIcon.read(appIcon) : AppIcon.read(AppIcon.detect(environment)), out);
        } catch (IOException e) {
            throw new ProfilingException("Cannot generate the usage profile " + out, e);
        }
        log.info("Usage profile written to {}", out);
    }

    /** The plan of the file, or {@link ExecutionPlan#none()} (no graph) if none was given or it does not exist. */
    private ExecutionPlan readPlan() throws IOException {
        ExecutionPlan plan = ExecutionPlanReader.read(
                ProfilingUtil.isBlank(executionPlanJson) ? null : Paths.get(executionPlanJson.trim()));
        if (!plan.isPresent()) {
            log.info("No execution plan file, the usage profile will not include the execution graph");
        }
        return plan;
    }
}
