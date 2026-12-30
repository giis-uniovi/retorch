/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.main;

import giis.retorch.profiling.shared.JsonUtil;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Properties;

import static giis.retorch.profiling.Base.TEST_PATH_INPUT;
import static giis.retorch.profiling.Base.html;
import static giis.retorch.profiling.Base.logged;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** {@link UsageProfileMain#run}: arguments, system properties and a whole run with a fresh price cache (no network). */
public class UsageProfileMainTests {

    private static final Map<String, String> NO_ENV = Collections.emptyMap();

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void testWrongArgumentsReturn1WithTheUsage() {
        for (int count : new int[]{0, 5, 8}) {
            String[] args = new String[count];
            Arrays.fill(args, "a");
            String log = String.join("\n", logged(UsageProfileMain.class,
                    () -> assertEquals(1, UsageProfileMain.run(args, new Properties(), NO_ENV))));
            assertTrue(log, log.startsWith("Usage: UsageProfileMain <planName>"));
        }
    }

    @Test
    public void testAnInvalidUsageFileReturns1WithoutPage() throws IOException {
        File csv = tmp.newFile("invalid.csv");
        Files.write(csv.toPath(), "kind;tjobname\nsample;tjoba\n".getBytes(StandardCharsets.UTF_8));
        File page = new File(tmp.getRoot(), "page.html");
        for (String usage : new String[]{new File(tmp.getRoot(), "none.csv").getPath(), csv.getPath()}) {
            String[] args = {"P", usage, page.getPath(), "westeurope", "eu-west-1", writeCache()};
            assertEquals(1, UsageProfileMain.run(args, new Properties(), NO_ENV));
            assertFalse(page.exists());
        }
    }

    @Test
    public void testSuccessfulRunUsesTheCacheAndTheProperties() throws IOException {
        File page = new File(tmp.getRoot(), "page.html");
        String[] args = {"MyPlan", TEST_PATH_INPUT + "usage.csv", page.getPath(), "westeurope", "eu-west-1", writeCache(),
            TEST_PATH_INPUT + "executionplan.json"};
        Properties props = new Properties();
        assertNull(UsageProfileMain.appIcon(props));
        assertEquals(0, UsageProfileMain.run(args, props, NO_ENV));
        assertTrue(html(page.toPath()).contains("\"plan\":\"MyPlan\""));
        assertTrue(html(page.toPath()).contains("\"graph\":{"));
        assertTrue("tjobb uses a browser", html(page.toPath()).contains("\"kind\":\"BROWSER_SERVICE\""));

        props.setProperty(UsageProfileApi.BROWSER_RESOURCES_PROPERTY, "chrome");
        props.setProperty(UsageProfileApi.APP_ICON_PROPERTY, " logo/mine.svg ");
        assertEquals(Paths.get("logo/mine.svg"), UsageProfileMain.appIcon(props));
        assertEquals(0, UsageProfileMain.run(Arrays.copyOf(args, 6), props, NO_ENV)); // the plan is optional
        assertTrue(html(page.toPath()).contains("\"graph\":null"));
        assertEquals(0, UsageProfileMain.run(args, props, NO_ENV));
        assertFalse("no TJob uses a chrome", html(page.toPath()).contains("\"kind\":\"BROWSER_SERVICE\""));
    }

    /** A price cache for the regions of the tests, fresh enough not to be downloaded again. */
    private String writeCache() throws IOException {
        File cache = new File(tmp.getRoot(), "prices.json");
        JsonUtil.writePretty(cache, PriceCatalog.builder().fetchedAt(System.currentTimeMillis())
                .regionsKey("azure=westeurope;aws=eu-west-1").addVm(new PriceCatalog.VmOffer("P", "r1", "big", 4, 8, 3.6))
                .addBrowser(new PriceCatalog.BrowserRate("AWS", "us-west-2", "Farm", "Chrome", 0.6)).build());
        return cache.getPath();
    }
}
