/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing.providers;

import com.fasterxml.jackson.databind.JsonNode;
import giis.retorch.profiling.usageprofile.dto.cost.ReservationOptionDTO;
import giis.retorch.profiling.usageprofile.pricing.IHttpClient;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import giis.retorch.profiling.usageprofile.pricing.PriceProviderRegistry;
import giis.retorch.profiling.usageprofile.pricing.ProviderRegions;
import giis.retorch.profiling.Base;
import giis.retorch.profiling.shared.JsonUtil;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;

/**
 * Benchmarks of the price catalogs each provider builds from canned HTTP responses (no network): the JSON written by
 * {@code JsonUtil.writePretty} is compared with the expected files, and so is the cache key of the registry.
 */
public class CatalogBenchmarkTests extends Base {

    private static final long FETCHED_AT = 1_700_000_000_000L;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private void assertCatalog(String provider, PriceCatalog catalog) throws IOException {
        PriceCatalog fixed = PriceCatalog.builder().fetchedAt(FETCHED_AT).regionsKey("bmk").merge(catalog).build();
        File file = new File(tmp.getRoot(), provider + ".json");
        JsonUtil.writePretty(file, fixed);
        assertBenchmark("catalog-" + provider + ".json", html(file.toPath()));
    }

    /** The answer of the first entry whose key is part of the url: {@code {text of the url, body}...}. */
    private static IHttpClient http(String[]... answers) {
        return url -> {
            for (String[] answer : answers) {
                if (url.contains(answer[0])) {
                    return stream(answer[1]);
                }
            }
            throw new IOException("Unexpected request: " + url);
        };
    }

    private static String azureItems(String... items) {
        return "{\"Items\":[" + String.join(",", items) + "]}";
    }

    private static String azureVm(String sku, String name, String product, String unit, double price) {
        return "{\"skuName\":\"" + sku + "\",\"armSkuName\":\"" + name + "\",\"productName\":\"" + product
                + "\",\"unitOfMeasure\":\"" + unit + "\",\"retailPrice\":" + price + "}";
    }

    private static String azureReservation(String term, String name, String product, double price) {
        return "{\"reservationTerm\":\"" + term + "\",\"armSkuName\":\"" + name + "\",\"productName\":\"" + product
                + "\",\"retailPrice\":" + price + "}";
    }

    private static String azureMeter(String meter, String unit, double price) {
        return "{\"meterName\":\"" + meter + "\",\"unitOfMeasure\":\"" + unit + "\",\"retailPrice\":" + price + "}";
    }

    /** Every item that must be ignored is cheaper than (or comes before) the good one. */
    @Test
    public void testAzureCatalog() throws IOException {
        String linux = "Virtual Machines Dsv5 Series";
        String d2 = "Standard_D2s_v5";
        String d4 = "Standard_D4s_v5";
        assertCatalog("azure", new AzurePrices(http(
                new String[]{"Reservation", azureItems(
                        azureReservation("3 Years", d2, linux, 1752),
                        azureReservation("1 Year", d2, linux, 876),
                        azureReservation("1 Year", d2, linux + " Windows", 1),
                        azureReservation("5 Years", d4, linux, 1))},
                new String[]{"Virtual%20Machines", azureItems(
                        azureVm(d2, d2, linux, "1 Hour", 0.2),
                        azureVm(d2, d2, linux, "1 Hour", 0.115),
                        azureVm(d2 + " Spot", d2, linux, "1 Hour", 0.01),
                        azureVm(d2 + " Low Priority", d2, linux, "1 Hour", 0.01),
                        azureVm(d2, d2, linux + " Windows", "1 Hour", 0.01),
                        azureVm(d2, d2, linux, "1 Month", 0.01),
                        azureVm("Unknown", "Unknown", linux, "1 Hour", 0.01),
                        azureVm(d4, d4, linux, "1 Hour", 0.23))},
                new String[]{"Container%20Instances", azureItems(
                        azureMeter("Standard vCPU Duration", "1 Hour", 0.0466),
                        azureMeter("Standard Memory Duration", "1 GB Hour", 0.00511),
                        azureMeter("Standard Windows Software Duration", "1 Hour", 1))},
                new String[]{"Storage", azureItems(
                        azureMeter("E10 LRS Disk Mount", "1/Month", 1.183),
                        azureMeter("E10 LRS Disk", "1/Hour", 1),
                        azureMeter("E10 LRS Disk", "1/Month", 9.6),
                        azureMeter("E10 LRS Disk", "1/Month", 1))})).fetch("westeurope"));
    }

    /** A product of an AWS price list, its attributes are {@code name, value} pairs. */
    private static String awsProduct(String sku, String family, String... attributes) {
        List<String> attrs = new ArrayList<>();
        for (int i = 0; i < attributes.length; i += 2) {
            attrs.add("\"" + attributes[i] + "\":\"" + attributes[i + 1] + "\"");
        }
        return "\"" + sku + "\":{\"sku\":\"" + sku + "\",\"productFamily\":\"" + family + "\",\"attributes\":{"
                + String.join(",", attrs) + "}}";
    }

    /** An EC2 instance; {@code wrong} is the position of the attribute that makes it not eligible (-1: it is a candidate). */
    private static String awsVm(String sku, String type, String vcpu, String memory, int wrong) {
        String[] eligible = {"operatingSystem", "Linux", "tenancy", "Shared", "preInstalledSw", "NA", "capacitystatus", "Used",
            "currentGeneration", "Yes"};
        if (wrong >= 0) {
            eligible[2 * wrong + 1] = "other";
        }
        List<String> attributes = new ArrayList<>(Arrays.asList("instanceType", type, "vcpu", vcpu, "memory", memory));
        attributes.addAll(Arrays.asList(eligible));
        return awsProduct(sku, "Compute Instance", attributes.toArray(new String[0]));
    }

    private static String awsPrice(String sku, String usd) {
        return "\"" + sku + "\":{\"T\":{\"priceDimensions\":{\"D\":{\"pricePerUnit\":{\"USD\":\"" + usd + "\"}}}}}";
    }

    /** A Reserved term as in the real file; the upfront fee (unit Quantity) is added when it is not null. */
    static String awsTerm(String code, String lease, String offeringClass, String purchase, String hourly, String fee) {
        String dims = "\"H\":{\"unit\":\"Hrs\",\"pricePerUnit\":{\"USD\":\"" + hourly + "\"}}"
                + (fee == null ? "" : ",\"Q\":{\"unit\":\"Quantity\",\"pricePerUnit\":{\"USD\":\"" + fee + "\"}}");
        return "\"" + code + "\":{\"priceDimensions\":{" + dims + "},\"termAttributes\":{\"LeaseContractLength\":\"" + lease
                + "\",\"OfferingClass\":\"" + offeringClass + "\",\"PurchaseOption\":\"" + purchase + "\"}}";
    }

    private static String awsOffer(List<String> products, List<String> prices, String reserved) {
        return "{\"products\":{" + String.join(",", products) + "},\"terms\":{\"OnDemand\":{" + String.join(",", prices)
                + "},\"Reserved\":{" + reserved + "}}}";
    }

    @Test
    public void testOfferAppliesTheSameFilterToBothPriceSections() throws IOException {
        List<String> products = Arrays.asList(awsVm("A", "skip", "2", "8 GiB", -1),
                awsVm("B", "keep", "2", "8 GiB", -1));
        String term = awsTerm("R", "1yr", "standard", "No Upfront", "0.001", null);
        String offer = awsOffer(products, Arrays.asList(awsPrice("A", "1"), awsPrice("B", "2")),
                "\"A\":{" + term + "},\"B\":{" + term + "}");
        Map<JsonNode, List<ReservationOptionDTO>> reserved = new LinkedHashMap<>();
        Map<JsonNode, Double> prices = AwsOfferReader.readOffer(stream(offer),
                product -> "keep".equals(AwsOfferReader.attr(product, "instanceType")), reserved);
        assertEquals(1, prices.size());
        assertEquals(prices.keySet(), reserved.keySet());
        JsonNode product = prices.keySet().iterator().next();
        assertEquals(2.0, prices.get(product), 0);
        assertEquals(1, reserved.get(product).size());

        reserved.clear();
        String noTerms = "{\"products\":{" + String.join(",", products) + "}}";
        assertEquals(0, AwsOfferReader.readOffer(stream(noTerms), item -> true, reserved).size());
        assertEquals(0, reserved.size());
    }

    /** Every product that must be ignored is cheaper than the good one, or would be an extra entry of the catalog. */
    @Test
    public void testAwsCatalog() throws IOException {
        List<String> products = new ArrayList<>(Arrays.asList(
                awsVm("DEARER", "m5.large", "2", "8 GiB", -1), awsVm("S1", "m5.large", "2", "8 GiB", -1),
                awsVm("SAME", "m5.large", "2", "8 GiB", -1), awsVm("S2", "c5.xlarge", "4", "8 GiB", -1),
                awsVm("NOMEM", "x.nomem", "2", "NA", -1), awsVm("NOCPU", "x.nocpu", "NA", "8 GiB", -1),
                awsVm("NOPRICE", "x.noprice", "2", "8 GiB", -1),
                awsProduct("GP3", "Storage", "volumeApiName", "gp3"), awsProduct("GP2", "Storage", "volumeApiName", "gp2"),
                awsProduct("SNAPSHOT", "Storage Snapshot", "volumeApiName", "gp3")));
        List<String> prices = new ArrayList<>(Arrays.asList(awsPrice("UNKNOWN", "0.01"),
                awsPrice("DEARER", "0.2"), awsPrice("S1", "0.096"), awsPrice("SAME", "0.096"), awsPrice("S2", "0.17"),
                awsPrice("NOMEM", "0.01"), awsPrice("NOCPU", "0.01"), "\"NOPRICE\":{}",
                awsPrice("GP3", "0.08"), awsPrice("GP2", "0.01"), awsPrice("SNAPSHOT", "0.01")));
        for (int i = 0; i < 5; i++) {
            products.add(awsVm("WRONG" + i, "m5.large", "2", "8 GiB", i));
            prices.add(awsPrice("WRONG" + i, "0.01"));
        }
        String reserved = "\"UNKNOWN\":{" + awsTerm("X", "1yr", "standard", "No Upfront", "0.01", null) + "},\"S2\":{"
                + awsTerm("X", "1yr", "convertible", "No Upfront", "0.01", null) + "},\"S1\":{"
                + String.join(",", awsTerm("A", "1yr", "standard", "No Upfront", "0.060", null),
                        awsTerm("B", "1yr", "standard", "All Upfront", "0.000", "525.6"),
                        awsTerm("C", "3yr", "standard", "All Upfront", "0.000", "788.4"),
                        awsTerm("D", "3yr", "standard", "No Upfront", "0.041", null)) + "}";
        String usage = AwsOfferReader.USAGE_TYPE;
        String fargate = awsOffer(Arrays.asList(
                awsProduct("CPU", "Compute", usage, "EU-Fargate-vCPU-Hours:perCPU", "regionCode", "eu-west-1"),
                awsProduct("MEM", "Compute", usage, "EU-Fargate-GB-Hours", "regionCode", "eu-west-1"),
                awsProduct("OTHER", "Compute", usage, "USE1-Fargate-GB-Hours", "regionCode", "us-east-1"),
                awsProduct("ARM", "Compute", usage, "EU-Fargate-ARM-GB-Hours", "regionCode", "eu-west-1")),
                Arrays.asList(awsPrice("CPU", "0.04048"), awsPrice("MEM", "0.004445"), awsPrice("OTHER", "9"),
                        awsPrice("ARM", "9")), "");
        assertCatalog("aws", new AwsPrices(http(
                new String[]{"https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonECS/current/index.json", fargate},
                new String[]{"https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonEC2/current/eu-west-1/index.json",
                    awsOffer(products, prices, reserved)})).fetch("eu-west-1"));
    }

    /** Only the browsers and devices that are paid by the minute. */
    @Test
    public void testDeviceFarmCatalog() throws IOException {
        String[][] rows = {{"A", "USW2-Windows-Chrome-automated-minute", "0.005"}, {"B", "USW2-Windows-IE-automated-minute", "0.005"},
            {"C", "USW2-Android-Device-Minute", "0.17"}, {"D", "USW2-Android-Device-Minute-Trial", "0.0"},
            {"E", "USW2-Android-Unmetered", "0.0"}, {"F", "USW2-iOS-Device-Slot-Month", "250.0"},
            {"FREE", "USW2-Windows-Edge-automated-minute", "0.0"}};
        List<String> products = new ArrayList<>();
        List<String> prices = new ArrayList<>();
        for (String[] r : rows) {
            products.add(awsProduct(r[0], "", AwsOfferReader.USAGE_TYPE, r[1], "regionCode", "us-west-2"));
            prices.add(awsPrice(r[0], r[2]));
        }
        products.add(awsProduct("UNPRICED", "", AwsOfferReader.USAGE_TYPE, "USW2-iOS-Device-Minute", "regionCode", "us-west-2"));
        assertCatalog("devicefarm", new DeviceFarmPrices(http(new String[]{
            "https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AWSDeviceFarm/current/index.json",
            awsOffer(products, prices, "")})).fetch("global"));
    }

    /**
     * Six OCPU counts (1 OCPU = 2 vCPU) with 8 and 16 GB each, priced with the cheapest flexible family: E3 and E4 tie and the
     * first one wins. The price list also has items that are never used: arm (free tier first), E6 Ax, Cloud@Customer, Optimized
     * and a family without memory item.
     */
    @Test
    public void testOracleCatalog() throws IOException {
        IHttpClient http = url -> {
            assertEquals(OracleCloudPrices.URL, url);
            return OptInProvidersTests.resource("oracle-products.json");
        };
        assertCatalog("oracle", new OracleCloudPrices(http).fetch("global"));
    }

    /**
     * The flex profiles of the two pages of plans (one is listed twice), not bx4 (not flex) nor 64 vCPU (too big). The price is the
     * one of the Instance-Hour metric, not the one of the dedicated hosts, and the volume is a GB-hour * 730.
     */
    @Test
    public void testIbmCatalog() throws IOException {
        assertCatalog("ibm", new IbmCloudPrices(new OptInProvidersTests.IbmCatalogHttp()).fetch("eu-de"));
    }

    @Test
    public void testRegionsKeys() throws IOException {
        PriceProviderRegistry registry = PriceProviderFactory.standard(NO_HTTP);
        Map<String, String> keys = new LinkedHashMap<>();
        keys.put("azure/aws only", registry.regionsKey(Base.azureAws("westeurope,northeurope", "eu-west-1")));
        keys.put("with oracle", registry.regionsKey(Base.azureAws("westeurope", "eu-west-1").with("oracle", "global")));
        keys.put("with oracle and ibm", registry.regionsKey(
                Base.azureAws("westeurope", "eu-west-1").with("oracle", "global").with("ibm", "us-south, eu-de")));
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> e : keys.entrySet()) {
            lines.add(e.getKey() + ": " + e.getValue());
        }
        assertBenchmark("regions-keys.txt", String.join("\n", lines) + "\n");
        assertEquals("only the opt-in providers are left out without regions", "azure=;aws=;ibm=eu-de",
                registry.regionsKey(ProviderRegions.none().with("ibm", "eu-de")));
    }
}
