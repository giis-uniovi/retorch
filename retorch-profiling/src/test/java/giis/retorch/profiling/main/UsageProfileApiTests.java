/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.main;

import static giis.retorch.profiling.Base.TEST_PATH_INPUT;
import giis.retorch.profiling.shared.ProfilingException;
import giis.retorch.profiling.usageprofile.pricing.IHttpClient;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import giis.retorch.profiling.usageprofile.pricing.PriceSource;
import giis.retorch.profiling.usageprofile.pricing.providers.PriceProviderFactory;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** {@link UsageProfileApi}: validation, the optional execution plan, the browser pattern and the end to end flow. */
public class UsageProfileApiTests {


    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static PriceCatalog catalog() {
        return PriceCatalog.builder().fetchedAt(1700000000000L)
                .addVm(new PriceCatalog.VmOffer("P", "r1", "big", 4, 8, 3.6)).build();
    }

    private String out(String name) {
        return new File(tmp.getRoot(), name).getPath();
    }

    private static String read(String file) throws IOException {
        return new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
    }

    private static UsageProfileApi api() {
        return new UsageProfileApi("P", TEST_PATH_INPUT + "usage.csv").setPrices(catalog());
    }

    @Test
    public void testNeedsPrices() {
        try {
            new UsageProfileApi("p", TEST_PATH_INPUT + "usage.csv").generate(out("a.html"));
            fail("no prices must be rejected");
        } catch (ProfilingException expected) {
            assertEquals("The usage profile needs prices: a PriceSource or a PriceCatalog", expected.getMessage());
        }
    }

    @Test
    public void testAnUnreadableUsageFileIsAProfilingException() {
        try {
            new UsageProfileApi("p", out("missing.csv")).setPrices(catalog()).generate(out("a.html"));
            fail("a missing usage file must be reported");
        } catch (ProfilingException expected) {
            assertTrue(expected.getMessage().contains("a.html"));
        }
    }

    @Test
    public void testMissingPlanFileMeansNoGraphButAnEmptyPlanMeansAnEmptyGraph() throws IOException {
        File plan = new File(tmp.getRoot(), "empty-plan.json");
        Files.write(plan.toPath(), "{\"tjobs\":[]}".getBytes(StandardCharsets.UTF_8));

        api().setExecutionPlan(out("missing.json")).generate(out("a.html"));
        api().setExecutionPlan(plan.getPath()).generate(out("b.html"));
        api().setExecutionPlan("  ").generate(out("c.html"));

        assertTrue(read(out("a.html")).contains("\"graph\":null"));
        assertTrue(read(out("c.html")).contains("\"graph\":null"));
        assertFalse(read(out("b.html")).contains("\"graph\":null"));
        assertTrue(read(out("b.html")).contains("\"graph\":{\"nodes\":[]}"));
    }

    @Test
    public void testBlankBrowserPatternMeansTheDefault() throws IOException {
        String plan = TEST_PATH_INPUT + "executionplan.json";
        api().setExecutionPlan(plan).generate(out("a.html"));
        api().setExecutionPlan(plan).setBrowserResourcePattern("   ").generate(out("b.html"));
        api().setExecutionPlan(plan).setBrowserResourcePattern(" browser ").generate(out("c.html"));
        assertEquals(read(out("a.html")), read(out("b.html")));
        assertEquals(read(out("a.html")), read(out("c.html")));
        assertEquals("browser", UsageProfileApi.DEFAULT_BROWSER_RESOURCES);
    }

    @Test
    public void testEndToEndWithAFixedEnvironment() throws IOException {
        Map<String, String> env = new HashMap<String, String>();
        env.put("GIT_URL", "git@github.com:org/shop.git");
        env.put("BRANCH_NAME", "feature");
        env.put("WORKSPACE", tmp.getRoot().getPath());

        new UsageProfileApi("MyPlan", TEST_PATH_INPUT + "usage.csv").setPrices(catalog()).setExecutionPlan(TEST_PATH_INPUT + "executionplan.json")
                .setEnvironment(env).generate(out("sub/page.html"));

        String page = read(out("sub/page.html"));
        assertTrue(page.contains("\"plan\":\"MyPlan\""));
        assertTrue(page.contains("https://github.com/org/shop"));
        assertTrue(page.contains("feature"));
        assertFalse(page.contains("/*DATA*/"));
    }

    @Test
    public void testTheLastPricesSetterWins() {
        // a PriceSource would need the network: the catalog set afterwards replaces it
        PriceSource source = new PriceSource(PriceProviderFactory.standard(IHttpClient.standard()));
        api().setPrices(source).setPrices(catalog()).generate(out("a.html"));
        assertTrue(new File(out("a.html")).isFile());
    }

    @Test
    public void testTheLastPriceSourceIsLoadedDuringGeneration() {
        PriceSource source = new PriceSource(PriceProviderFactory.standard(IHttpClient.standard())) {
            @Override
            public PriceCatalog load() throws IOException {
                throw new IOException("price source unavailable");
            }
        };
        UsageProfileApi api = api().setPrices(source);
        try {
            api.generate(out("page.html"));
            fail("The selected source must be loaded");
        } catch (ProfilingException expected) {
            assertTrue(expected.getMessage().contains("page.html"));
            assertEquals("price source unavailable", expected.getCause().getMessage());
        }
        assertFalse(new File(out("page.html")).exists());
    }
}
