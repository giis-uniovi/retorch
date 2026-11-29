/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing.providers;

import giis.retorch.profiling.usageprofile.pricing.IHttpClient;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import giis.retorch.profiling.usageprofile.pricing.PriceProviderRegistry;
import giis.retorch.profiling.usageprofile.TestFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import giis.retorch.profiling.Base;
import giis.retorch.profiling.shared.JsonUtil;
import giis.retorch.profiling.usageprofile.dto.cost.ReservationOptionDTO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Benchmarks of the price catalogs each provider builds from canned data (no network): the JSON written by
 * {@code JsonUtil.writePretty} is compared with the expected files, and so is the cache key of the registry.
 */
public class CatalogBenchmarkTests extends Base {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final long FETCHED_AT = 1_700_000_000_000L;
    private static final IHttpClient NO_HTTP = url -> {
        throw new IOException("no network in tests");
    };

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private void assertCatalog(String provider, PriceCatalog catalog) throws IOException {
        PriceCatalog fixed = PriceCatalog.builder().fetchedAt(FETCHED_AT).regionsKey("bmk").merge(catalog).build();
        File file = new File(tmp.getRoot(), provider + ".json");
        JsonUtil.writePretty(file, fixed);
        assertBenchmark("catalog-" + provider + ".json", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
    }

    private static List<JsonNode> array(String json) throws IOException {
        List<JsonNode> result = new ArrayList<>();
        for (JsonNode node : MAPPER.readTree(json)) {
            result.add(node);
        }
        return result;
    }

    @Test
    public void testAzureCatalog() throws IOException {
        PriceCatalog.Builder out = PriceCatalog.builder();
        AzurePrices azure = new AzurePrices(NO_HTTP);
        Map<String, List<ReservationOptionDTO>> reservations = AzurePrices.parseReservations(array("["
                + "{\"reservationTerm\":\"1 Year\",\"retailPrice\":876.0,\"armSkuName\":\"Standard_D2s_v5\",\"productName\":\"Virtual Machines Dsv5 Series\",\"unitOfMeasure\":\"1 Hour\",\"type\":\"Reservation\"},"
                + "{\"reservationTerm\":\"3 Years\",\"retailPrice\":1752.0,\"armSkuName\":\"Standard_D2s_v5\",\"productName\":\"Virtual Machines Dsv5 Series\",\"unitOfMeasure\":\"1 Hour\",\"type\":\"Reservation\"},"
                + "{\"reservationTerm\":\"1 Year\",\"retailPrice\":5,\"armSkuName\":\"Other\",\"productName\":\"x\"}]"));
        azure.parseVms(array("["
                + "{\"skuName\":\"Standard_D2s_v5\",\"armSkuName\":\"Standard_D2s_v5\",\"productName\":\"Virtual Machines Dsv5 Series\",\"unitOfMeasure\":\"1 Hour\",\"retailPrice\":0.115},"
                + "{\"skuName\":\"Standard_D2s_v5 Spot\",\"armSkuName\":\"Standard_D2s_v5\",\"productName\":\"Virtual Machines Dsv5 Series\",\"unitOfMeasure\":\"1 Hour\",\"retailPrice\":0.02},"
                + "{\"skuName\":\"Standard_D4s_v5\",\"armSkuName\":\"Standard_D4s_v5\",\"productName\":\"Virtual Machines Dsv5 Series\",\"unitOfMeasure\":\"1 Hour\",\"retailPrice\":0.23},"
                + "{\"skuName\":\"Standard_D2s_v5\",\"armSkuName\":\"Standard_D2s_v5\",\"productName\":\"Virtual Machines Dsv5 Series Windows\",\"unitOfMeasure\":\"1 Hour\",\"retailPrice\":0.2}]"),
                reservations, "westeurope", out);
        azure.parseContainers(array("[{\"meterName\":\"Standard vCPU Duration\",\"retailPrice\":0.0466},"
                + "{\"meterName\":\"Standard Memory Duration\",\"retailPrice\":0.00511},"
                + "{\"meterName\":\"Standard Windows Software Duration\",\"retailPrice\":1}]"), "westeurope", out);
        azure.parseDisks(array("[{\"meterName\":\"E10 LRS Disk Mount\",\"unitOfMeasure\":\"1/Month\",\"retailPrice\":1.183},"
                + "{\"meterName\":\"E10 LRS Disk\",\"unitOfMeasure\":\"1/Month\",\"retailPrice\":9.6}]"), "westeurope", out);
        assertCatalog("azure", out.build());
    }

    private static String ec2Attrs(String type, String vcpu, String mem) {
        return "\"attributes\":{\"instanceType\":\"" + type + "\",\"vcpu\":\"" + vcpu + "\",\"memory\":\"" + mem
                + "\",\"operatingSystem\":\"Linux\",\"tenancy\":\"Shared\",\"preInstalledSw\":\"NA\",\"capacitystatus\":\"Used\","
                + "\"currentGeneration\":\"Yes\"}";
    }

    private static String term(String code, String lease, String purchase, String hourly, String fee) {
        String dims = "\"S1." + code + ".H\":{\"unit\":\"Hrs\",\"pricePerUnit\":{\"USD\":\"" + hourly + "\"}}";
        if (fee != null) {
            dims += ",\"S1." + code + ".Q\":{\"unit\":\"Quantity\",\"description\":\"Upfront Fee\",\"pricePerUnit\":{\"USD\":\""
                    + fee + "\"}}";
        }
        return "\"S1." + code + "\":{\"offerTermCode\":\"" + code + "\",\"sku\":\"S1\",\"priceDimensions\":{" + dims
                + "},\"termAttributes\":{\"LeaseContractLength\":\"" + lease + "\",\"PurchaseOption\":\"" + purchase
                + "\",\"OfferingClass\":\"standard\"}}";
    }

    @Test
    public void testAwsCatalog() throws IOException {
        String json = "{\"products\":{"
                + "\"S1\":{\"sku\":\"S1\",\"productFamily\":\"Compute Instance\"," + ec2Attrs("m5.large", "2", "8 GiB") + "},"
                + "\"S2\":{\"sku\":\"S2\",\"productFamily\":\"Compute Instance\"," + ec2Attrs("c5.xlarge", "4", "8 GiB") + "},"
                + "\"S3\":{\"sku\":\"S3\",\"productFamily\":\"Storage\",\"attributes\":{\"volumeApiName\":\"gp3\"}}},"
                + "\"terms\":{\"OnDemand\":{"
                + "\"S1\":{\"S1.T\":{\"priceDimensions\":{\"S1.T.R\":{\"unit\":\"Hrs\",\"pricePerUnit\":{\"USD\":\"0.096\"}}}}},"
                + "\"S2\":{\"S2.T\":{\"priceDimensions\":{\"S2.T.R\":{\"unit\":\"Hrs\",\"pricePerUnit\":{\"USD\":\"0.17\"}}}}},"
                + "\"S3\":{\"S3.T\":{\"priceDimensions\":{\"S3.T.R\":{\"unit\":\"GB-Mo\",\"pricePerUnit\":{\"USD\":\"0.08\"}}}}}},"
                + "\"Reserved\":{\"S1\":{"
                + term("A", "1yr", "No Upfront", "0.060", null) + ","
                + term("B", "1yr", "All Upfront", "0.000", "525.6") + ","
                + term("C", "3yr", "All Upfront", "0.000", "788.4") + ","
                + term("D", "3yr", "No Upfront", "0.041", null) + "}}}}";
        Map<JsonNode, List<ReservationOptionDTO>> reserved = new HashMap<>();
        Map<JsonNode, Double> offer = AwsOfferReader.readOffer(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)),
                p -> p.path("attributes").has("instanceType") || "Storage".equals(p.path("productFamily").asText()), reserved);
        PriceCatalog.Builder out = PriceCatalog.builder();
        AwsPrices aws = new AwsPrices(NO_HTTP);
        aws.parseEc2(offer, reserved, "eu-west-1", out);

        String fargate = "{\"products\":{"
                + "\"F1\":{\"sku\":\"F1\",\"attributes\":{\"usagetype\":\"EU-Fargate-vCPU-Hours:perCPU\"}},"
                + "\"F2\":{\"sku\":\"F2\",\"attributes\":{\"usagetype\":\"EU-Fargate-GB-Hours\"}}},"
                + "\"terms\":{\"OnDemand\":{"
                + "\"F1\":{\"F1.T\":{\"priceDimensions\":{\"F1.T.R\":{\"unit\":\"hours\",\"pricePerUnit\":{\"USD\":\"0.04048\"}}}}},"
                + "\"F2\":{\"F2.T\":{\"priceDimensions\":{\"F2.T.R\":{\"unit\":\"GB-Hours\",\"pricePerUnit\":{\"USD\":\"0.004445\"}}}}}}}}";
        Map<JsonNode, Double> fargateOffer = AwsOfferReader.readOffer(
                new ByteArrayInputStream(fargate.getBytes(StandardCharsets.UTF_8)), p -> true);
        aws.parseFargate(fargateOffer, "eu-west-1", out);
        assertCatalog("aws", out.build());
    }

    @Test
    public void testDeviceFarmCatalog() throws IOException {
        String[][] rows = {{"A", "USW2-Windows-Chrome-automated-minute", "0.005"}, {"B", "USW2-Windows-IE-automated-minute", "0.005"},
            {"C", "USW2-Android-Device-Minute", "0.17"}, {"D", "USW2-Android-Device-Minute-Trial", "0.0"},
            {"E", "USW2-Android-Unmetered", "0.0"}, {"F", "USW2-iOS-Device-Slot-Month", "250.0"}};
        StringBuilder products = new StringBuilder();
        StringBuilder terms = new StringBuilder();
        for (String[] r : rows) {
            String sep = products.length() == 0 ? "" : ",";
            products.append(sep).append("\"").append(r[0]).append("\":{\"sku\":\"").append(r[0])
                    .append("\",\"attributes\":{\"usagetype\":\"").append(r[1]).append("\",\"regionCode\":\"us-west-2\"}}");
            terms.append(sep).append("\"").append(r[0]).append("\":{\"T\":{\"priceDimensions\":{\"D\":{\"pricePerUnit\":{\"USD\":\"")
                    .append(r[2]).append("\"}}}}}");
        }
        JsonNode offer = MAPPER.readTree("{\"products\":{" + products + "},\"terms\":{\"OnDemand\":{" + terms + "}}}");
        PriceCatalog.Builder out = PriceCatalog.builder();
        new DeviceFarmPrices(NO_HTTP).parse(offer, out);
        assertCatalog("devicefarm", out.build());
    }

    @Test
    public void testOracleCatalog() throws IOException {
        IHttpClient http = url -> OptInProvidersTests.resource("oracle-products.json");
        assertCatalog("oracle", new OracleCloudPrices(http).fetch("global"));
    }

    @Test
    public void testIbmCatalog() throws IOException {
        assertCatalog("ibm", new IbmCloudPrices(new OptInProvidersTests.IbmCatalogHttp()).fetch("eu-de"));
    }

    @Test
    public void testRegionsKeys() throws IOException {
        PriceProviderRegistry registry = PriceProviderFactory.standard(NO_HTTP);
        Map<String, String> keys = new LinkedHashMap<>();
        keys.put("azure/aws only", registry.regionsKey(TestFixtures.azureAws("westeurope,northeurope", "eu-west-1")));
        keys.put("with oracle", registry.regionsKey(TestFixtures.azureAws("westeurope", "eu-west-1").with("oracle", "global")));
        keys.put("with oracle and ibm", registry.regionsKey(
                TestFixtures.azureAws("westeurope", "eu-west-1").with("oracle", "global").with("ibm", "us-south, eu-de")));
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> e : keys.entrySet()) {
            lines.add(e.getKey() + ": " + e.getValue());
        }
        assertBenchmark("regions-keys.txt", String.join("\n", lines) + "\n");
    }
}
