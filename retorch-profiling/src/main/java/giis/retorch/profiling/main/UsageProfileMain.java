/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.main;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.pricing.IHttpClient;
import giis.retorch.profiling.usageprofile.pricing.PriceSource;
import giis.retorch.profiling.usageprofile.pricing.providers.PriceProviderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Command line entry point used by the generated Jenkins pipeline to build the usage profile of an
 * execution.
 * <pre>
 * java -jar retorch-profiling-&lt;version&gt;-cli.jar
 *      planName usageCsv outputHtml azureRegions awsRegions priceCacheFile [executionPlanJson]
 * </pre>
 * The opt-in providers (Oracle Cloud, IBM Cloud) read their regions from the system properties
 * {@code usageprofile-regions-oracle} / {@code usageprofile-regions-ibm} (comma separated), e.g.
 * {@code java -Dusageprofile-regions-ibm=us-south,eu-de -jar ...}; without them they are disabled.
 * The logo of the application under test is {@code .retorch/app-icon.svg} of the workspace; the system property
 * {@code usageprofile-app-icon=<path>} uses another SVG file instead.
 */
public final class UsageProfileMain {

    private static final Logger log = LoggerFactory.getLogger(UsageProfileMain.class);
    private static final int PRICE_CACHE_HOURS = 24;
    private static final int MIN_ARGS = 6;
    private static final int MAX_ARGS = 7;

    private UsageProfileMain() {
    }

    /** The file of the system property {@value UsageProfileRequest#APP_ICON_PROPERTY}, or null (blank) to detect it in the workspace. */
    private static Path appIconOverride() {
        String file = System.getProperty(UsageProfileRequest.APP_ICON_PROPERTY);
        String trimmed = ProfilingUtil.trimToNull(file);
        return trimmed == null ? null : Paths.get(trimmed);
    }

    public static void main(String[] args) throws IOException {
        if (args.length < MIN_ARGS || args.length > MAX_ARGS) {
            log.error("Usage: UsageProfileMain <planName> <usageCsv> <outputHtml> <azureRegions> <awsRegions> <priceCacheFile> [executionPlanJson]");
            System.exit(1);
        }
        PriceSource prices = new PriceSource(PriceProviderFactory.standard(IHttpClient.standard()))
                .setRegions("azure", args[3]).setRegions("aws", args[4]).setCacheFile(args[5])
                .setMaxAgeHours(PRICE_CACHE_HOURS).setRegionsFromSystemProperties(System.getProperties());
        new UsageProfileApi().generate(UsageProfileRequest.builder(args[0], args[1], args[2]).prices(prices)
                .executionPlan(args.length == MAX_ARGS ? args[MAX_ARGS - 1] : null).appIcon(appIconOverride()).build());
    }
}
