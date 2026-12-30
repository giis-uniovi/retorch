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
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** {@code PricingFetcher.fetchOrLoad} with a fake provider: no network. */
public class PricingFetcherTests {

    private static final long NOW = 1700000000000L;
    private static final long MAX_AGE = 1_000L;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private final FakeProvider provider = new FakeProvider();

    /** A provider that returns one VM named after the region. */
    private static final class FakeProvider implements IPriceProvider {
        final List<String> calls = new ArrayList<>();
        /** The region that cannot be fetched. */
        String failing = "";

        @Override
        public String id() {
            return "fake";
        }

        @Override
        public String name() {
            return "Fake";
        }

        @Override
        public PriceCatalog fetch(String region) throws IOException {
            calls.add(region);
            if (failing.equals(region)) {
                throw new IOException("down");
            }
            return PriceCatalog.builder().addVm(new PriceCatalog.VmOffer("Fake", region, "vm-" + region, 2, 4, 0.1)).build();
        }
    }

    private PriceCatalog fetchOrLoad(String regions, File file) throws IOException {
        return new PricingFetcher(new PriceProviderRegistry().register(provider), Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC))
                .fetchOrLoad(ProviderRegions.none().with("fake", regions), file, MAX_AGE);
    }

    private static void cache(File file, long fetchedAt, String regionsKey) throws IOException {
        new PriceCache(file).save(PriceCatalog.builder().fetchedAt(fetchedAt).regionsKey(regionsKey)
                .addVm(new PriceCatalog.VmOffer("Fake", "r", "cached", 1, 1, 1)).build());
    }

    @Test
    public void testTheCacheIsUsedUntilItExpires() throws IOException {
        File file = new File(tmp.getRoot(), "prices.json");
        cache(file, NOW - MAX_AGE + 1, "fake=a,b");
        assertEquals("cached", fetchOrLoad("a,b", file).vms.get(0).name);
        assertTrue(provider.calls.isEmpty());

        cache(file, NOW - MAX_AGE, "fake=a,b");
        PriceCatalog fresh = fetchOrLoad("a,b", file);
        PriceCatalog saved = new PriceCache(file).load("fake=a,b");
        assertEquals(Arrays.asList("a", "b"), provider.calls);
        for (PriceCatalog catalog : Arrays.asList(fresh, saved)) {
            assertEquals(2, catalog.vms.size());
            assertEquals("vm-a", catalog.vms.get(0).name);
            assertEquals(NOW, catalog.fetchedAtEpochMs);
        }
        assertEquals("the cache is of other regions", "vm-c", fetchOrLoad("c", file).vms.get(0).name);
    }

    @Test
    public void testWithoutNewPricesTheExpiredCacheIsUsedWithWarnings() throws IOException {
        File file = new File(tmp.getRoot(), "prices.json");
        provider.failing = "a";
        IOException e = assertThrows(IOException.class, () -> fetchOrLoad("a", file));
        assertEquals("No prices could be obtained: [Fake prices for a not available: down]", e.getMessage());

        cache(file, NOW - 10_000L, "fake=a");
        PriceCatalog loaded = fetchOrLoad("a", file);
        assertEquals("cached", loaded.vms.get(0).name);
        assertEquals(Arrays.asList("Prices could not be refreshed, using the cache from " + Instant.ofEpochMilli(NOW - 10_000L),
                "Fake prices for a not available: down"), loaded.warnings);
        assertEquals("the date and the regions of the prices are kept", NOW - 10_000L, loaded.fetchedAtEpochMs);
        assertEquals("fake=a", loaded.regionsKey);
    }

    @Test
    public void testAFailingRegionIsAWarningAndIncompletePricesAreNotCached() throws IOException {
        File file = new File(tmp.getRoot(), "prices.json");
        provider.failing = "bad";
        PriceCatalog incomplete = fetchOrLoad("good,bad", file);
        assertEquals(1, incomplete.vms.size());
        assertEquals(Arrays.asList("Fake prices for bad not available: down"), incomplete.warnings);
        assertFalse(file.exists());

        provider.failing = "";
        assertTrue(fetchOrLoad("good,bad", file).warnings.isEmpty());
        assertTrue(file.exists());
    }
}
