/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.main;

import static giis.retorch.profiling.Base.TEST_PATH_INPUT;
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
import java.util.Collections;
import java.util.Map;
import java.util.Properties;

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
    public void testWrongArgumentCountReturns1() {
        assertEquals(1, UsageProfileMain.run(new String[0], new Properties(), NO_ENV));
        assertEquals(1, UsageProfileMain.run(new String[]{"a", "b", "c", "d", "e"}, new Properties(), NO_ENV));
        assertEquals(1, UsageProfileMain.run(new String[]{"a", "b", "c", "d", "e", "f", "g", "h"}, new Properties(), NO_ENV));
    }

    @Test
    public void testAppIconPropertyIsParsedWithoutTouchingSystem() {
        Properties props = new Properties();
        assertNull(UsageProfileMain.appIcon(props));
        props.setProperty(UsageProfileApi.APP_ICON_PROPERTY, "   ");
        assertNull(UsageProfileMain.appIcon(props));
        props.setProperty(UsageProfileApi.APP_ICON_PROPERTY, " logo/mine.svg ");
        assertEquals(Paths.get("logo/mine.svg"), UsageProfileMain.appIcon(props));
    }

    @Test
    public void testAMissingUsageFileReturns1WithoutThrowing() throws IOException {
        String cache = writeCache();
        assertEquals(1, UsageProfileMain.run(new String[]{"P", new File(tmp.getRoot(), "none.csv").getPath(),
            new File(tmp.getRoot(), "o.html").getPath(), "westeurope", "eu-west-1", cache}, new Properties(), NO_ENV));
    }

    @Test
    public void testInvalidSampleReturns1WithoutWritingAPage() throws IOException {
        File csv = tmp.newFile("invalid.csv");
        String input = "kind;tjobname;stage;item;start;end;cpu_percent;mem_bytes;disk_bytes\n"
                + "sample;tjoba;0;web;1700000012;;invalid;1024;0\n";
        Files.write(csv.toPath(), input.getBytes(StandardCharsets.UTF_8));
        File report = new File(tmp.getRoot(), "page.html");
        String[] args = {"P", csv.getPath(), report.getPath(), "westeurope", "eu-west-1", writeCache()};

        assertEquals(1, UsageProfileMain.run(args, new Properties(), NO_ENV));
        assertFalse(report.exists());
    }

    @Test
    public void testSuccessfulRunUsesTheCacheAndTheProperties() throws IOException {
        String cache = writeCache();
        String out = new File(tmp.getRoot(), "page.html").getPath();
        Properties props = new Properties();
        props.setProperty(UsageProfileApi.BROWSER_RESOURCES_PROPERTY, "chrome");
        props.setProperty(UsageProfileApi.APP_ICON_PROPERTY, new File(tmp.getRoot(), "no-logo.svg").getPath());

        int code = UsageProfileMain.run(new String[]{"MyPlan", TEST_PATH_INPUT + "usage.csv", out, "westeurope", "eu-west-1", cache,
            TEST_PATH_INPUT + "executionplan.json"}, props, NO_ENV);

        assertEquals(0, code);
        String page = new String(Files.readAllBytes(Paths.get(out)), StandardCharsets.UTF_8);
        assertTrue(page.contains("\"plan\":\"MyPlan\""));
        assertTrue(page.contains("\"graph\":{"));
    }

    /** A price cache for the regions of the tests, fresh enough not to be downloaded again. */
    private String writeCache() throws IOException {
        File cache = new File(tmp.getRoot(), "prices.json");
        PriceCatalog catalog = PriceCatalog.builder().fetchedAt(System.currentTimeMillis())
                .regionsKey("azure=westeurope;aws=eu-west-1")
                .addVm(new PriceCatalog.VmOffer("P", "r1", "big", 4, 8, 3.6)).build();
        JsonUtil.writePretty(cache, catalog);
        return cache.getPath();
    }
}
