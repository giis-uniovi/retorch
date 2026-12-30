/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.main;

import com.fasterxml.jackson.databind.JsonNode;
import giis.retorch.profiling.shared.ProfilingException;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import giis.retorch.profiling.usageprofile.pricing.PriceProviderRegistry;
import giis.retorch.profiling.usageprofile.pricing.PriceSource;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static giis.retorch.profiling.Base.TEST_PATH_INPUT;
import static giis.retorch.profiling.Base.embeddedJson;
import static giis.retorch.profiling.Base.html;
import static giis.retorch.profiling.Base.logged;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** {@link UsageProfileApi}: validation, the optional execution plan, the browser pattern and the end to end flow. */
public class UsageProfileApiTests {

    private static final String PLAN = TEST_PATH_INPUT + "executionplan.json";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static PriceCatalog catalog() {
        return PriceCatalog.builder().fetchedAt(1700000000000L)
                .addVm(new PriceCatalog.VmOffer("P", "r1", "big", 4, 8, 3.6)).build();
    }

    private String out(String name) {
        return new File(tmp.getRoot(), name).getPath();
    }

    private static UsageProfileApi api() {
        return new UsageProfileApi("P", TEST_PATH_INPUT + "usage.csv").setPrices(catalog());
    }

    private String page(UsageProfileApi api) throws IOException {
        api.generate(out("page.html"));
        return html(Paths.get(out("page.html")));
    }

    /** The last prices win, and they are loaded during the generation. */
    @Test
    public void testAProfileThatCannotBeGeneratedIsAProfilingExceptionWithoutPage() throws IOException {
        PriceSource down = new PriceSource(new PriceProviderRegistry()) {
            @Override
            public PriceCatalog load() throws IOException {
                throw new IOException("price source unavailable");
            }
        };
        String page = out("page.html");
        String noPrices = "The usage profile needs prices: a PriceSource or a PriceCatalog";
        String[] messages = {noPrices, noPrices, noPrices,
            "Cannot generate the usage profile " + page + ". Caused by: java.nio.file.NoSuchFileException: " + out("missing.csv"),
            "Cannot generate the usage profile " + page + ". Caused by: java.io.IOException: price source unavailable"};
        UsageProfileApi[] invalid = {new UsageProfileApi("P", TEST_PATH_INPUT + "usage.csv"),
            api().setPrices((PriceCatalog) null), api().setPrices((PriceSource) null),
            new UsageProfileApi("P", out("missing.csv")).setPrices(catalog()), api().setPrices(down)};
        for (int i = 0; i < invalid.length; i++) {
            UsageProfileApi api = invalid[i];
            assertEquals(messages[i], assertThrows(ProfilingException.class, () -> api.generate(page)).getMessage());
        }
        assertFalse(new File(page).exists());
        assertTrue(page(api().setPrices(down).setPrices(catalog())).contains("\"plan\":\"P\""));
    }

    @Test
    public void testReusingTheFacadeLoadsFreshPricesAndUsesCurrentOptions() throws IOException {
        PriceSource source = new PriceSource(new PriceProviderRegistry()) {
            private long loads;

            @Override
            public PriceCatalog load() {
                return PriceCatalog.builder().fetchedAt(++loads).addVm(catalog().vms.get(0)).build();
            }
        };
        UsageProfileApi facade = api().setPrices(source).setExecutionPlan(PLAN);
        JsonNode first = embeddedJson(page(facade));
        assertEquals(1, first.get("pricesFetchedAt").asLong());
        assertTrue(first.get("graph").has("nodes"));

        JsonNode second = embeddedJson(page(facade.setExecutionPlan(null)));
        assertEquals(2, second.get("pricesFetchedAt").asLong());
        assertTrue(second.get("graph").isNull());
        assertEquals(first.get("alternatives"), second.get("alternatives"));
    }

    @Test
    public void testTheGraphNeedsAPlanFileAndABlankPatternIsTheDefaultOne() throws IOException {
        for (String missing : new String[]{null, "  ", out("missing.json")}) {
            List<String> log = logged(UsageProfileProcessor.class, () -> api().setExecutionPlan(missing).generate(out("page.html")));
            assertTrue(html(Paths.get(out("page.html"))).contains("\"graph\":null"));
            assertEquals("No execution plan file, the usage profile will not include the execution graph", log.get(0));
        }
        for (String empty : new String[]{"{\"tjobs\":[]}", "{\"tjobs\":null}"}) {
            Files.write(Paths.get(out("empty.json")), empty.getBytes(StandardCharsets.UTF_8));
            List<String> log = logged(UsageProfileProcessor.class, () -> api().setExecutionPlan(out("empty.json")).generate(out("page.html")));
            assertEquals("Usage profile written to " + out("page.html"), String.join("\n", log));
            assertTrue("an empty plan is an empty graph", html(Paths.get(out("page.html"))).contains("\"graph\":{\"nodes\":[]}"));
        }

        PriceCatalog browsers = PriceCatalog.builder().addVm(new PriceCatalog.VmOffer("P", "r1", "big", 4, 8, 3.6))
                .addBrowser(new PriceCatalog.BrowserRate("AWS", "us-west-2", "Farm", "Chrome", 0.6)).build();
        String[][] patterns = {{null, "true"}, {"  ", "true"}, {" BROWSER ", "true"}, {"selenium", "false"}};
        for (String[] pattern : patterns) {
            String page = page(api().setPrices(browsers).setExecutionPlan(PLAN).setBrowserResourcePattern(pattern[0]));
            assertEquals(pattern[0], Boolean.valueOf(pattern[1]), page.contains("\"kind\":\"BROWSER_SERVICE\""));
        }
    }

    @Test
    public void testEndToEndWithAFixedEnvironment() throws IOException {
        Map<String, String> env = new HashMap<>();
        env.put("GIT_URL", "git@github.com:org/shop.git");
        env.put("BRANCH_NAME", "feature");
        env.put("WORKSPACE", tmp.getRoot().getPath());

        api().setExecutionPlan(PLAN).setEnvironment(env).generate(out("sub/page.html"));

        String page = html(Paths.get(out("sub/page.html")));
        assertTrue(page.contains("\"sut\":{\"name\":\"shop\",\"url\":\"https://github.com/org/shop\",\"branch\":\"feature\"}"));
        assertTrue("without environment", page(api().setEnvironment(null)).contains("\"sut\":{\"name\":"));
    }
}
