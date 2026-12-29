/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static giis.retorch.profiling.Base.azureAws;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** {@code PricingFetcher.fetchOrLoad} with canned HTTP responses and fake providers: no network. */
public class PricingFetcherTests {

    private static final long NOW = 1700000000000L;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** A provider that returns one VM named after the region, or fails. */
    private static class FakeProvider implements IPriceProvider {
        final String id;
        final String configId;
        final boolean fails;
        final List<String> calls = new ArrayList<>();

        FakeProvider(String id, String configId, boolean fails) {
            this.id = id;
            this.configId = configId;
            this.fails = fails;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String configId() {
            return configId;
        }

        /** Like the real Device Farm: global, only when AWS has regions. */
        @Override
        public List<String> regionsFor(ProviderRegions config) {
            if ("aws-devicefarm".equals(id)) {
                return config.regions("aws").isEmpty() ? new ArrayList<String>() : java.util.Collections.singletonList("global");
            }
            return config.regions(configId);
        }

        @Override
        public String name() {
            return "Fake";
        }

        @Override
        public PriceCatalog fetch(String region) throws IOException {
            calls.add(region);
            if (fails) {
                throw new IOException("boom");
            }
            return PriceCatalog.builder().addVm(new PriceCatalog.VmOffer("Fake", region, "vm-" + region, 2, 4, 0.1)).build();
        }
    }

    private static FakeProvider azure(boolean fails) {
        return new FakeProvider("azure", "azure", fails);
    }

    private static FakeProvider aws(boolean fails) {
        return new FakeProvider("aws", "aws", fails);
    }

    private static FakeProvider deviceFarm(boolean fails) {
        return new FakeProvider("aws-devicefarm", "aws", fails);
    }

    private static PricingFetcher fetcher(IPriceProvider azure, IPriceProvider aws, IPriceProvider deviceFarm) {
        return new PricingFetcher(new PriceProviderRegistry().register(azure).register(aws).register(deviceFarm),
                Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC));
    }

    private static PriceCatalog cached(long fetchedAt, String regionsKey) {
        return PriceCatalog.builder().fetchedAt(fetchedAt).regionsKey(regionsKey)
                .addVm(new PriceCatalog.VmOffer("Fake", "r", "cached", 1, 1, 1)).build();
    }

    @Test
    public void testFreshCacheIsUsedWithoutCallingTheProviders() throws IOException {
        File file = new File(tmp.getRoot(), "prices.json");
        new PriceCache(file).save(cached(NOW - 3600_000L + 1, "azure=a;aws="));
        FakeProvider azure = azure(false);
        PriceCatalog loaded = fetcher(azure, aws(false), deviceFarm(false))
                .fetchOrLoad(azureAws("a", ""), file, 3600_000L);
        assertEquals("cached", loaded.vms.get(0).name);
        assertTrue(azure.calls.isEmpty());
    }

    @Test
    public void testExpiredCacheIsRefetchedAndSaved() throws IOException {
        File file = new File(tmp.getRoot(), "prices.json");
        new PriceCache(file).save(cached(NOW - 1_000L, "azure=a,b;aws="));
        FakeProvider azure = azure(false);
        PriceCatalog fresh = fetcher(azure, aws(false), deviceFarm(false))
                .fetchOrLoad(azureAws("a,b", ""), file, 1_000L);
        assertEquals(2, fresh.vms.size());
        assertEquals("vm-a", fresh.vms.get(0).name);
        assertEquals(java.util.Arrays.asList("a", "b"), azure.calls);
        assertEquals("azure=a,b;aws=", fresh.regionsKey);
        assertEquals(NOW, fresh.fetchedAtEpochMs);
        PriceCatalog saved = new PriceCache(file).load("azure=a,b;aws=");
        assertEquals(2, saved.vms.size());
        assertEquals(NOW, saved.fetchedAtEpochMs);
    }

    @Test
    public void testCacheFromOtherRegionsIsIgnored() throws IOException {
        File file = new File(tmp.getRoot(), "prices.json");
        new PriceCache(file).save(cached(NOW, "azure=other;aws="));
        PriceCatalog fresh = fetcher(azure(false), aws(false), deviceFarm(false))
                .fetchOrLoad(azureAws("a", ""), file, 3600_000L);
        assertEquals("vm-a", fresh.vms.get(0).name);
    }

    @Test
    public void testAllProvidersFailingFallsBackToTheExpiredCacheWithWarnings() throws IOException {
        File file = new File(tmp.getRoot(), "prices.json");
        new PriceCache(file).save(cached(NOW - 10_000L, "azure=a;aws="));
        PriceCatalog loaded = fetcher(azure(true), aws(true), deviceFarm(true))
                .fetchOrLoad(azureAws("a", ""), file, 1_000L);
        assertEquals("cached", loaded.vms.get(0).name);
        assertEquals(2, loaded.warnings.size());
        assertEquals("Prices could not be refreshed, using the cache from " + Instant.ofEpochMilli(loaded.fetchedAtEpochMs),
                loaded.warnings.get(0));
        assertTrue(loaded.warnings.get(1).contains("Fake prices for a not available: boom"));
    }

    @Test
    public void testNothingAvailableThrows() throws IOException {
        File file = new File(tmp.getRoot(), "none.json");
        try {
            fetcher(azure(true), aws(true), deviceFarm(true))
                    .fetchOrLoad(azureAws("a", ""), file, 1_000L);
            fail("no prices and no cache must fail");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("No prices could be obtained"));
        }
    }

    @Test
    public void testOneFailingRegionOnlyAddsAWarning() throws IOException {
        File file = new File(tmp.getRoot(), "prices.json");
        IPriceProvider flaky = new IPriceProvider() {
            @Override
            public String id() {
                return "azure";
            }

            @Override
            public String name() {
                return "Flaky";
            }

            @Override
            public PriceCatalog fetch(String region) throws IOException {
                if ("bad".equals(region)) {
                    throw new IOException("down");
                }
                return PriceCatalog.builder().addVm(new PriceCatalog.VmOffer("Flaky", region, "ok", 1, 1, 1)).build();
            }
        };
        PriceCatalog fresh = fetcher(flaky, aws(false), deviceFarm(false))
                .fetchOrLoad(azureAws("good,bad", ""), file, 1_000L);
        assertEquals(1, fresh.vms.size());
        assertEquals(1, fresh.warnings.size());
        assertTrue(fresh.warnings.get(0).contains("Flaky prices for bad not available: down"));
    }

    @Test
    public void testIncompletePricesAreNotCached() throws IOException {
        File file = new File(tmp.getRoot(), "prices.json");
        IPriceProvider failsOnce = new FakeProvider("azure", "azure", false) {
            @Override
            public PriceCatalog fetch(String region) throws IOException {
                PriceCatalog prices = super.fetch(region);
                if (calls.size() == 1) {
                    throw new IOException("down");
                }
                return prices;
            }
        };
        PricingFetcher fetcher = fetcher(failsOnce, aws(false), deviceFarm(false));

        PriceCatalog incomplete = fetcher.fetchOrLoad(azureAws("a", "r"), file, 3600_000L);
        assertEquals(1, incomplete.warnings.size());
        assertFalse(file.exists());

        PriceCatalog complete = fetcher.fetchOrLoad(azureAws("a", "r"), file, 3600_000L);
        assertTrue(complete.warnings.isEmpty());
        assertTrue(file.exists());
    }

    @Test
    public void testDeviceFarmIsFetchedOnceAndOnlyWhenAwsIsEnabled() throws IOException {
        FakeProvider deviceFarm = deviceFarm(false);
        fetcher(azure(false), aws(false), deviceFarm)
                .fetchOrLoad(azureAws("a", ""), new File(tmp.getRoot(), "a.json"), 1_000L);
        assertTrue(deviceFarm.calls.isEmpty());
        fetcher(azure(false), aws(false), deviceFarm)
                .fetchOrLoad(azureAws("", "r1,r2"), new File(tmp.getRoot(), "b.json"), 1_000L);
        assertEquals(1, deviceFarm.calls.size());
    }
}
