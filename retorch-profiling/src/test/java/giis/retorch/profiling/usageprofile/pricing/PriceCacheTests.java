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
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** The local cache of the prices ({@link PriceCache}) and the fluent {@link PriceSource}; no concrete provider is needed. */
public class PriceCacheTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** A provider without network. */
    private static final class StubProvider implements IPriceProvider {
        private final String id;
        private final boolean optional;

        StubProvider(String id, boolean optional) {
            this.id = id;
            this.optional = optional;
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
            return optional;
        }

        @Override
        public PriceCatalog fetch(String region) throws IOException {
            throw new IOException("stub");
        }
    }

    @Test
    public void testSaveAndLoadKeepTheCatalogAndCreateTheFolder() throws IOException {
        File file = new File(new File(tmp.getRoot(), "sub"), "v.json");
        PriceCache cache = new PriceCache(file);
        assertEquals(file.getPath(), cache.toString());
        assertNull("no file", cache.load("k"));
        PriceCatalog current = PriceCatalog.builder().regionsKey("k").addVm(vm("P", "x", 1, 1, 1)
                .withReservations(Arrays.asList(ReservationOptionDTO.allUpfront(1, 8760)))).build();
        cache.save(current);
        PriceCatalog loaded = cache.load("k");
        assertEquals(PriceCatalog.SCHEMA_VERSION, loaded.schemaVersion);
        assertEquals(1.0, loaded.vms.get(0).reservations.get(0).effectiveHourly, 1e-9);
        assertNull("other regions", cache.load("other"));
        File inAFile = new File(new File(file, "sub"), "v.json");
        assertThrows(IOException.class, () -> new PriceCache(inAFile).save(current));
    }

    /** Without version (the first format), with another one and with a file that was not completely written. */
    @Test
    public void testInvalidCachesAreIgnored() throws IOException {
        File file = new File(tmp.getRoot(), "cache.json");
        for (String json : new String[]{"{\"regionsKey\":\"k\",\"vms\":[]}", "{\"schemaVersion\":2,\"regionsKey\":\"k\",\"vms\":[]}",
            "{\"schemaVersion\":3,\"regionsKey\":\"k\",\"vms\":[{"}) {
            Files.write(file.toPath(), json.getBytes(StandardCharsets.UTF_8));
            assertNull(json, new PriceCache(file).load("k"));
        }
    }

    @Test
    public void testPriceSourceUsesTheCacheOfItsRegions() throws IOException {
        PriceProviderRegistry registry = new PriceProviderRegistry().register(new StubProvider("azure", false))
                .register(new StubProvider("oracle", true)).register(new StubProvider("ibm", true));
        Properties props = new Properties();
        props.setProperty("usageprofile-regions-azure", "not an opt-in provider");
        props.setProperty("usageprofile-regions-ibm", " eu-de , us-south ");
        File file = new File(tmp.getRoot(), "prices.json");
        PriceSource source = new PriceSource(registry).setRegions("azure", "westeurope").setRegions("oracle", "global")
                .setRegions("ibm", "ignored").setRegionsFromSystemProperties(props).setCacheFile(file.getPath()).setMaxAgeHours(1);
        String key = "azure=westeurope;oracle=global;ibm=eu-de,us-south";
        assertEquals(key, registry.regionsKey(source.regions()));

        JsonUtil.writePretty(file, PriceCatalog.builder().fetchedAt(System.currentTimeMillis()).regionsKey(key)
                .addVm(vm("P", "cached", 1, 1, 1)).build());
        PriceCatalog loaded = source.load();
        assertEquals("cached", loaded.vms.get(0).name);
        assertTrue("one hour old at most, so the providers are not called", loaded.warnings.isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new PriceSource(null));
    }
}
