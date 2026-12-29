/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing.providers;

import com.fasterxml.jackson.databind.JsonNode;
import giis.retorch.profiling.Base;
import giis.retorch.profiling.usageprofile.dto.cost.ReservationOptionDTO;
import giis.retorch.profiling.usageprofile.pricing.AbstractPriceProvider;
import giis.retorch.profiling.usageprofile.pricing.IHttpClient;
import giis.retorch.profiling.usageprofile.pricing.IPriceProvider;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import giis.retorch.profiling.usageprofile.pricing.PriceProviderRegistry;
import giis.retorch.profiling.usageprofile.pricing.PricingFetcher;
import giis.retorch.profiling.usageprofile.pricing.ProviderRegions;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static giis.retorch.profiling.Base.MAPPER;
import static giis.retorch.profiling.Base.NO_HTTP;
import static giis.retorch.profiling.Base.stream;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Proves that a new provider is one small class plus a registration, and tests the helpers of
 * {@link AbstractPriceProvider} and of the shared AWS and reservation helpers. No network: the standard providers get an HTTP that always fails.
 */
public class PriceProviderExtensibilityTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** The whole cost of a new provider: id, name and its parsing. Region "bad" fails. */
    private static final class FakeCloudPrices extends AbstractPriceProvider {
        final List<String> calls = new ArrayList<>();

        FakeCloudPrices(IHttpClient http) {
            super(http, "fakecloud", "FakeCloud", "FakeCloud");
        }

        @Override
        protected void collect(String region, PriceCatalog.Builder out) throws IOException {
            calls.add(region);
            if ("bad".equals(region)) {
                throw new IOException("quota");
            }
            for (JsonNode item : pages("http://fake/prices?r=" + region, "items", "next")) {
                out.addVm(vm(region, item.path("name").asText(), 2, 8, item.path("usd").asDouble()));
            }
            out.addBrowser(browser(region, "FakeGrid", "Chrome", 0.01));
        }
    }

    /** Two pages of canned responses. */
    private static IHttpClient fakeCloudHttp() {
        return url -> {
            String body = url.endsWith("page2")
                    ? "{\"items\":[{\"name\":\"small\",\"usd\":0.5}],\"next\":\"\"}"
                    : "{\"items\":[{\"name\":\"tiny\",\"usd\":0.1}],\"next\":\"http://fake/page2\"}";
            return stream(body);
        };
    }

    /** The regions are fetched one by one; the failures, also those of the real providers without network, are warnings. */
    @Test
    public void testNewProviderContributesToTheCatalogAndTheOthersFailIndependently() throws IOException {
        FakeCloudPrices fake = new FakeCloudPrices(fakeCloudHttp());
        PriceProviderRegistry registry = PriceProviderFactory.standard(NO_HTTP).register(fake);
        ProviderRegions regions = Base.azureAws("westeurope", "eu-west-1").with("fakecloud", "r1,bad,r2");
        PriceCatalog catalog = new PricingFetcher(registry).fetchOrLoad(regions, new File(tmp.getRoot(), "p.json"), 1_000L);

        assertEquals("azure=westeurope;aws=eu-west-1;fakecloud=r1,bad,r2", catalog.regionsKey);
        assertEquals(Arrays.asList("r1", "bad", "r2"), fake.calls);
        assertEquals(4, catalog.vms.size());
        assertEquals("FakeCloud", catalog.vms.get(0).provider);
        assertEquals("tiny", catalog.vms.get(0).name);
        assertEquals("the second page", "small", catalog.vms.get(1).name);
        assertEquals(2, catalog.browsers.size());
        assertEquals("FakeGrid", catalog.browsers.get(0).service);
        assertEquals(Arrays.asList("Azure prices for westeurope not available: no network in tests",
                "AWS prices for eu-west-1 not available: no network in tests",
                "AWS Device Farm prices not available: no network in tests",
                "FakeCloud prices for bad not available: quota"), catalog.warnings);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> registry.register(new AzurePrices(NO_HTTP)));
        assertEquals("Price provider id already registered: azure", e.getMessage());
    }

    @Test
    public void testDeviceFarmFollowsTheAwsRegions() {
        DeviceFarmPrices df = new DeviceFarmPrices(NO_HTTP);
        assertEquals("aws-devicefarm", df.id());
        assertEquals("aws", df.configId());
        assertEquals(Arrays.asList("global"), df.regionsFor(Base.azureAws("", "eu-west-1,us-east-1")));
        assertTrue(df.regionsFor(Base.azureAws("westeurope", "")).isEmpty());
    }

    // ---- shared helpers

    @Test
    public void testReservationTermsAreOneAndThreeYearsAndKeepTheCheapestOption() {
        String[][] terms = {{"1 Year", "1"}, {"3 Years", "3"}, {"1yr", "1"}, {"3yr", "3"}, {"5 Years", "0"}, {"Monthly", "0"}, {null, "0"}};
        for (String[] term : terms) {
            assertEquals(term[0], Integer.parseInt(term[1]), Reservations.termYears(term[0]));
        }
        List<ReservationOptionDTO> options = new ArrayList<>();
        for (double[] option : new double[][]{{3, 3000}, {1, 1000}, {1, 900}, {1, 950}}) {
            Reservations.addCheapest(options, ReservationOptionDTO.allUpfront((int) option[0], option[1]));
        }
        Reservations.sortByTerm(options);
        assertEquals(2, options.size());
        assertEquals(1, options.get(0).termYears);
        assertEquals(900.0 / ReservationOptionDTO.HOURS_PER_YEAR, options.get(0).effectiveHourly, 1e-9);
        assertEquals(3, options.get(1).termYears);
    }

    /** Only the standard terms without or with all the upfront payment; zero is a price, a missing one is not. */
    @Test
    public void testPricesThatAreZeroOrMissing() throws IOException {
        String terms = "{" + String.join(",",
                CatalogBenchmarkTests.awsTerm("A", "1yr", "standard", "No Upfront", "0", null),
                CatalogBenchmarkTests.awsTerm("B", "3yr", "standard", "All Upfront", "9", "0"),
                CatalogBenchmarkTests.awsTerm("C", "1yr", "standard", "All Upfront", "0", null),
                CatalogBenchmarkTests.awsTerm("D", "3yr", "standard", "No Upfront", "NA", null),
                CatalogBenchmarkTests.awsTerm("E", "1yr", "standard", "Partial Upfront", "0", "0"),
                CatalogBenchmarkTests.awsTerm("F", "3yr", "convertible", "No Upfront", "0", null),
                CatalogBenchmarkTests.awsTerm("G", "5yr", "standard", "No Upfront", "0", null)) + "}";
        List<ReservationOptionDTO> options = AwsReservations.options(MAPPER.readTree(terms));
        assertEquals(2, options.size());
        assertEquals(1, options.get(0).termYears);
        assertEquals(ReservationOptionDTO.Payment.NO_UPFRONT, options.get(0).payment);
        assertEquals(0, options.get(0).effectiveHourly, 0);
        assertEquals(3, options.get(1).termYears);
        assertEquals(ReservationOptionDTO.Payment.ALL_UPFRONT, options.get(1).payment);

        String price = "{\"T\":{\"priceDimensions\":{\"CN\":{\"pricePerUnit\":{\"CNY\":\"9\"}}%s}}}";
        assertEquals(0, AwsOfferReader.firstUsdPrice(MAPPER.readTree(
                String.format(price, ",\"US\":{\"pricePerUnit\":{\"USD\":\"0\"}}"))), 0);
        assertNull(AwsOfferReader.firstUsdPrice(MAPPER.readTree(String.format(price, ""))));

        for (IPriceProvider provider : Arrays.asList(new AwsPrices(url -> stream("{}")), new AzurePrices(url -> stream("{}")))) {
            PriceCatalog empty = provider.fetch("r1");
            assertTrue(provider.name(), empty.vms.isEmpty() && empty.containers.isEmpty() && empty.storage.isEmpty());
        }
    }
}
