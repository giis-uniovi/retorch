/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.main;

import giis.retorch.profiling.shared.ProfilingException;
import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.pricing.IHttpClient;
import giis.retorch.profiling.usageprofile.pricing.PriceSource;
import giis.retorch.profiling.usageprofile.pricing.providers.PriceProviderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Properties;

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
 * {@code usageprofile-app-icon=<path>} uses another SVG file instead. {@code usageprofile-browser-resources} sets the
 * case-insensitive regular expression matched anywhere in a browser resource id. This class reads the system properties
 * and the environment.
 */
public final class UsageProfileMain {

    private static final Logger log = LoggerFactory.getLogger(UsageProfileMain.class);
    private static final int PRICE_CACHE_HOURS = 24;
    private static final int MIN_ARGS = 6;
    private static final int MAX_ARGS = 7;

    private UsageProfileMain() {
    }

    /** Exits with a non-zero code on error (the generated Jenkins script relies on it); does nothing on success. */
    public static void main(String[] args) {
        int code = run(args, System.getProperties(), System.getenv());
        if (code != 0) {
            System.exit(code);
        }
    }

    /**
     * Runs the command line without touching {@code System}.
     *
     * @param args     the command line arguments
     * @param sysProps the system properties ({@code usageprofile-*})
     * @param env      the environment variables
     * @return 0 when the usage profile was written; 1 on a wrong number of arguments or a {@link ProfilingException}
     */
    static int run(String[] args, Properties sysProps, Map<String, String> env) {
        if (args.length < MIN_ARGS || args.length > MAX_ARGS) {
            log.error("Usage: UsageProfileMain <planName> <usageCsv> <outputHtml> <azureRegions> <awsRegions> <priceCacheFile> [executionPlanJson]");
            return 1;
        }
        try {
            PriceSource prices = new PriceSource(PriceProviderFactory.standard(IHttpClient.standard()))
                    .setRegions("azure", args[3]).setRegions("aws", args[4]).setCacheFile(args[5])
                    .setMaxAgeHours(PRICE_CACHE_HOURS).setRegionsFromSystemProperties(sysProps);
            new UsageProfileApi(args[0], args[1]).setPrices(prices)
                    .setExecutionPlan(args.length == MAX_ARGS ? args[MAX_ARGS - 1] : null)
                    .setBrowserResourcePattern(sysProps.getProperty(UsageProfileApi.BROWSER_RESOURCES_PROPERTY))
                    .setAppIcon(appIcon(sysProps)).setEnvironment(env).generate(args[2]);
            return 0;
        } catch (ProfilingException e) {
            log.error("The usage profile could not be generated: {}", e.getMessage());
            return 1;
        }
    }

    /** The file of the property {@value UsageProfileApi#APP_ICON_PROPERTY}, or null (blank) to detect it in the workspace. */
    static Path appIcon(Properties sysProps) {
        String file = ProfilingUtil.trimToNull(sysProps.getProperty(UsageProfileApi.APP_ICON_PROPERTY));
        return file == null ? null : Paths.get(file);
    }
}
