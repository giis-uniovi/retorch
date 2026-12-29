/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing.providers;

import com.fasterxml.jackson.databind.JsonNode;
import giis.retorch.profiling.usageprofile.pricing.IHttpClient;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import org.junit.Test;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static giis.retorch.profiling.Base.MAPPER;
import static giis.retorch.profiling.Base.stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * The opt-in providers Oracle Cloud and IBM Cloud when a part of their price lists is missing (no network). The catalogs of the
 * complete responses, trimmed from the real public APIs, are in {@link CatalogBenchmarkTests}.
 */
public class OptInProvidersTests {

    private static final double EPS = 1e-9;
    private static final String RES = "/pricing/";

    static InputStream resource(String name) throws IOException {
        InputStream in = OptInProvidersTests.class.getResourceAsStream(RES + name);
        if (in == null) {
            throw new FileNotFoundException(name);
        }
        return in;
    }

    // ---- Oracle

    /** An item of the price list with these prices: {@code "<currency> <model> <value>"}. */
    private static String oracleItem(String name, String metric, String... prices) {
        List<String> currencies = new ArrayList<>();
        for (String price : prices) {
            String[] p = price.split(" ");
            currencies.add("{\"currencyCode\":\"" + p[0] + "\",\"prices\":[{\"model\":\"" + p[1] + "\",\"value\":" + p[2] + "}]}");
        }
        return "{\"displayName\":\"" + name + "\",\"serviceCategory\":\"Compute - Virtual Machine\",\"metricName\":\"" + metric
                + "\",\"currencyCodeLocalizations\":[" + String.join(",", currencies) + "]}";
    }

    private static PriceCatalog oracle(String... items) throws IOException {
        return new OracleCloudPrices(url -> stream("{\"items\":[" + String.join(",", items) + "]}")).fetch("global");
    }

    private static final String BLOCK = oracleItem(OracleCloudPrices.BLOCK_VOLUME, OracleCloudPrices.BLOCK_VOLUME_METRIC,
            "USD PAY_AS_YOU_GO 0", "USD PAY_AS_YOU_GO 0.0255");
    private static final String E5_OCPU = oracleItem("Compute - Standard - E5 - OCPU", "OCPU Per Hour", "USD PAY_AS_YOU_GO 0.03");
    private static final String E5_MEMORY = oracleItem("Compute - Standard - E5 - Memory", "Gigabyte Per Hour",
            "USD PAY_AS_YOU_GO 0.002");

    @Test
    public void testOraclePaysTheFirstTierWithAPriceAndIgnoresTheFamiliesWithoutOne() throws IOException {
        PriceCatalog catalog = oracle(BLOCK, E5_OCPU, E5_MEMORY,
                oracleItem(OracleCloudPrices.BLOCK_VOLUME, "Performance Units Per Gigabyte Per Month", "USD PAY_AS_YOU_GO 0.0017"),
                oracleItem("Compute - Standard - E5 - OCPU", "OCPU Per Month", "USD PAY_AS_YOU_GO 0.01"),
                oracleItem("Compute - Standard - E4 - OCPU", "OCPU Per Hour", "EUR PAY_AS_YOU_GO 0.01", "USD MONTHLY_COMMIT 0.01"),
                oracleItem("Compute - Standard - E4 - Memory", "Gigabyte Per Hour", "USD PAY_AS_YOU_GO 0.001"));
        assertEquals("VM.Flex.E5.1ocpu-8gb", catalog.vms.get(0).name);
        assertEquals(0.03 + 8 * 0.002, catalog.vms.get(0).hourly, EPS);
        assertEquals("the free tier is not the price", 0.0255, catalog.storage.get(0).gbMonth, EPS);
    }

    @Test
    public void testOracleIncompletePriceListsFailWithTheMissingItem() {
        String noFamily = "Oracle price list has no flexible compute family";
        String[][] cases = {
            {noFamily, BLOCK},
            {noFamily, BLOCK + "," + E5_OCPU},
            {noFamily, BLOCK + "," + E5_MEMORY},
            {"Oracle price list has no 'Storage - Block Volume - Storage' item", E5_OCPU + "," + E5_MEMORY}};
        for (String[] c : cases) {
            IOException e = assertThrows(IOException.class, () -> oracle(c[1]));
            assertTrue(e.getMessage(), e.getMessage().startsWith(c[0]));
        }
    }

    // ---- IBM

    /** Catalog responses: plans (2 pages) and volume plans from the fixtures; deployments and prices built from them. */
    static final class IbmCatalogHttp implements IHttpClient {
        final Map<String, String> planNames = new HashMap<>();
        /** Plan name -> regions where it has a deployment (others: only eu-de and us-south). */
        final Map<String, List<String>> deployedIn = new HashMap<>();
        /** Plan name -> metrics of its price, instead of the ones of the fixtures. */
        final Map<String, String> metrics = new HashMap<>();
        String volumePlans = "ibm-volume-plans.json";

        IbmCatalogHttp() throws IOException {
            for (String f : new String[]{"ibm-instance-plans-1.json", "ibm-instance-plans-2.json", "ibm-volume-plans.json"}) {
                for (JsonNode plan : MAPPER.readTree(resource(f)).path("resources")) {
                    planNames.put(plan.path("id").asText(), plan.path("name").asText());
                }
            }
        }

        @Override
        public InputStream open(String url) throws IOException {
            String path = url.substring(IbmCloudPrices.CATALOG.length());
            if (path.equals("is.instance/plan?languages=en")) {
                return resource("ibm-instance-plans-1.json");
            } else if (path.startsWith("is.instance/plan?") && path.contains("_offset=50")) {
                return resource("ibm-instance-plans-2.json");
            } else if (path.equals("is.volume/plan?languages=en")) {
                return resource(volumePlans);
            } else if (path.endsWith("/deployment?languages=en")) {
                return deployments(path.substring(0, path.indexOf('/')));
            } else if (path.endsWith("/pricing")) {
                return pricing(path.substring(0, path.indexOf('/')));
            }
            throw new FileNotFoundException(url);
        }

        private InputStream deployments(String planId) {
            String name = planNames.get(planId);
            List<String> regions = deployedIn.containsKey(name) ? deployedIn.get(name)
                    : Arrays.asList("eu-de", "us-south");
            StringBuilder sb = new StringBuilder("{\"resources\":[");
            for (String r : regions) {
                sb.append(sb.charAt(sb.length() - 1) == '[' ? "" : ",")
                        .append("{\"id\":\"").append(planId).append(':').append(r).append("\",\"geo_tags\":[\"")
                        .append(r).append("\"]}");
            }
            return stream(sb.append("]}").toString());
        }

        private InputStream pricing(String deploymentId) throws IOException {
            String planId = deploymentId.substring(0, deploymentId.indexOf(':'));
            String region = deploymentId.substring(deploymentId.indexOf(':') + 1);
            String name = planNames.get(planId);
            if (metrics.containsKey(name)) {
                return stream("{\"metrics\":[" + metrics.get(name) + "]}");
            }
            if ("gen2-volume-general-purpose".equals(name)) {
                return resource("ibm-pricing-volume-eu-de.json");
            }
            if ("bxf-4x16".equals(name) && "eu-de".equals(region)) {
                return resource("ibm-pricing-bxf-4x16-eu-de.json");
            }
            int vcpu = Integer.parseInt(name.substring(name.indexOf('-') + 1, name.lastIndexOf('x')));
            return stream("{\"metrics\":[" + ibmMetric("part-is.instance-hours-" + name, "Instance-Hour", "USD", "{\"price\":" + vcpu * 0.05 + "}")
                    + "]}");
        }
    }

    private static String ibmMetric(String id, String unit, String currency, String price) {
        return "{\"metric_id\":\"" + id + "\",\"charge_unit\":\"" + unit + "\",\"amounts\":[{\"currency\":\"" + currency
                + "\",\"prices\":[" + price + "]}]}";
    }

    /** Each profile and the block storage are priced or skipped on their own. */
    @Test
    public void testIbmProfilesWithoutAPriceAreWarnings() throws IOException {
        IbmCatalogHttp http = new IbmCatalogHttp();
        String id = "part-is.instance-hours-bxf-2x8";
        http.metrics.put("bxf-2x8", String.join(",", ibmMetric("other", "Instance-Hour", "USD", "{\"price\":9}"),
                ibmMetric(id, "Core-Hour", "USD", "{\"price\":9}"), ibmMetric(id, "Instance-Hour", "EUR", "{\"price\":9}"),
                ibmMetric(id, "Instance-Hour", "USD", ""), ibmMetric(id, "Instance-Hour", "USD", "{\"price\":0.1}")));
        http.metrics.put("bxf-4x16", ibmMetric("part-is.instance-hours-bxf-4x16", "Instance-Hour", "EUR", "{\"price\":9}"));
        http.deployedIn.put("cxf-4x8", Arrays.asList("eu-de"));
        http.volumePlans = "ibm-instance-plans-2.json"; // no volume plan in it

        PriceCatalog catalog = new IbmCloudPrices(http).fetch("us-south");

        assertEquals(2, catalog.vms.size());
        assertEquals("bxf-2x8", catalog.vms.get(0).name);
        assertEquals(0.1, catalog.vms.get(0).hourly, EPS);
        assertEquals("mxf-4x32", catalog.vms.get(1).name);
        assertTrue(catalog.storage.isEmpty());
        assertEquals(Arrays.asList(
                "IBM Cloud profile bxf-4x16 not priced in us-south: metric part-is.instance-hours-bxf-4x16 not found",
                "IBM Cloud profile cxf-4x8 not priced in us-south: no deployment in us-south",
                "IBM Cloud block storage not priced in us-south: plan gen2-volume-general-purpose not found"), catalog.warnings);
        IOException e = assertThrows(IOException.class, () -> new IbmCloudPrices(http).fetch("mars-1"));
        assertEquals("no priced bxf/cxf/mxf profile found in the IBM catalog for mars-1", e.getMessage());
    }
}
