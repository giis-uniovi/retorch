/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing;

import giis.retorch.profiling.shared.JsonUtil;
import giis.retorch.profiling.usageprofile.dto.cost.ReservationOptionDTO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Properties;

import static giis.retorch.profiling.Base.vm;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** The local cache of the prices ({@link PriceCache}) and the fluent {@link PriceSource}; no concrete provider is needed. */
public class PriceCacheTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** An opt-in provider that is never asked for prices; the tests only look at the regions it gets. */
    private static class OptInStub implements IPriceProvider {
        private final String id;

        OptInStub(String id) {
            this.id = id;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String name() {
            return id;
        }

        @Override
        public boolean optional() {
            return true;
        }

        @Override
        public PriceCatalog fetch(String region) throws IOException {
            throw new IOException("stub");
        }
    }

    @Test
    public void testCacheWithoutOrWithAnotherSchemaVersionIsIgnored() throws IOException {
        File old = new File(tmp.getRoot(), "old.json");
        Files.write(old.toPath(), ("{\"fetchedAtEpochMs\":" + System.currentTimeMillis()
                + ",\"regionsKey\":\"azure=;aws=\",\"vms\":[],\"containers\":[],\"storage\":[],\"warnings\":[]}")
                .getBytes(StandardCharsets.UTF_8));
        assertEquals(0, JsonUtil.mapper().readValue(old, PriceCatalog.class).schemaVersion);
        assertNull("a cache without version is not used", new PriceCache(old).load("azure=;aws="));
        try {
            new PricingFetcher(new PriceProviderRegistry()).fetchOrLoad(ProviderRegions.none(), old, 3600_000L);
            fail("the cache without version must not be used");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("No prices"));
        }
    }

    @Test
    public void testCorruptCacheIsIgnoredAndReplaced() throws IOException {
        File corrupt = new File(tmp.getRoot(), "corrupt.json");
        Files.write(corrupt.toPath(), "{\"schemaVersion\":3,\"vms\":[{".getBytes(StandardCharsets.UTF_8));
        assertNull(new PriceCache(corrupt).load("k"));

        PriceProviderRegistry registry = new PriceProviderRegistry().register(new OptInStub("fake") {
            @Override
            public PriceCatalog fetch(String region) {
                return PriceCatalog.builder().addVm(vm("P", "fetched", 1, 1, 1)).build();
            }
        });
        ProviderRegions regions = ProviderRegions.none().with("fake", "r1");
        PriceCatalog fresh = new PricingFetcher(registry).fetchOrLoad(regions, corrupt, 3600_000L);
        assertEquals("fetched", fresh.vms.get(0).name);
        assertEquals("fetched", new PriceCache(corrupt).load(registry.regionsKey(regions)).vms.get(0).name);
    }

    @Test
    public void testSaveAndLoadKeepTheCatalogAndCreateTheFolder() throws IOException {
        File cache = new File(new File(tmp.getRoot(), "sub"), "v.json");
        PriceCatalog current = PriceCatalog.builder().regionsKey("k").addVm(vm("P", "x", 1, 1, 1)
                .withReservations(Arrays.asList(ReservationOptionDTO.allUpfront(1, 8760)))).build();
        new PriceCache(cache).save(current);
        PriceCatalog loaded = new PriceCache(cache).load("k");
        assertEquals(PriceCatalog.SCHEMA_VERSION, loaded.schemaVersion);
        assertEquals(1.0, loaded.vms.get(0).reservations.get(0).effectiveHourly, 1e-9);
        assertNull("other regions", new PriceCache(cache).load("other"));
        assertNull("no file", new PriceCache(new File(tmp.getRoot(), "none.json")).load("k"));
    }

    @Test
    public void testPriceSourceUsesTheCacheForTheSameRegions() throws IOException {
        PriceCatalog catalog = PriceCatalog.builder().fetchedAt(System.currentTimeMillis())
                .regionsKey("azure=westeurope;aws=eu-west-1").addVm(vm("P", "cached", 1, 1, 1)).build();
        File cache = new File(tmp.getRoot(), "source-prices.json");
        new PriceCache(cache).save(catalog);
        PriceCatalog loaded = new PriceSource(new PriceProviderRegistry().register(new OptInStub("azure")).register(new OptInStub("aws")))
                .setRegions("azure", "westeurope").setRegions("aws", "eu-west-1").setCacheFile(cache.getPath())
                .setMaxAgeHours(1).load();
        assertEquals("cached", loaded.vms.get(0).name);
    }

    @Test
    public void testPriceSourceReadsTheRegionsOfOptInProvidersFromTheGivenProperties() {
        PriceProviderRegistry registry = new PriceProviderRegistry().register(new OptInStub("oracle")).register(new OptInStub("ibm"));
        Properties props = new Properties();
        props.setProperty("usageprofile-regions-oracle", "global");
        props.setProperty("usageprofile-regions-ibm", " eu-de , us-south ");
        PriceSource source = new PriceSource(registry).setRegions("oracle", "ignored")
                .setRegionsFromSystemProperties(props);
        assertEquals(Arrays.asList("global"), source.regions().regions("oracle"));
        assertEquals(Arrays.asList("eu-de", "us-south"), source.regions().regions("ibm"));

        PriceSource none = new PriceSource(registry).setRegions("ibm", "a").setRegionsFromSystemProperties(new Properties());
        assertEquals(Arrays.asList("a"), none.regions().regions("ibm"));
        assertTrue(none.regions().regions("oracle").isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testPriceSourceNeedsARegistry() {
        new PriceSource(null);
    }
}
