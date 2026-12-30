/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.usageprofile.dto.cost.CostReportDTO;
import giis.retorch.profiling.usageprofile.dto.cost.ReservationOptionDTO;
import giis.retorch.profiling.usageprofile.dto.report.SutInfoDTO;
import giis.retorch.profiling.usageprofile.measurement.ExecutionMeasurements;

import com.fasterxml.jackson.databind.JsonNode;
import giis.retorch.profiling.main.UsageProfileApi;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import giis.retorch.profiling.usageprofile.cost.CostCalculator;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

import static giis.retorch.profiling.Base.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UsageProfileGeneratorTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** The names that the scripts of the page read. The values are compared in {@link PageJsonBenchmarkTests}. */
    @Test
    public void testJsonContractMatchesWhatTheUsageProfilePageReads() throws IOException {
        PriceCatalog catalog = smallCatalogBuilder(smallCatalog().vms.get(0).withReservations(Arrays.asList(
                new ReservationOptionDTO(1, ReservationOptionDTO.Payment.NO_UPFRONT, 0.5),
                ReservationOptionDTO.allUpfront(3, 8760 * 3 * 0.25)))).build();
        ExecutionMeasurements m = containers();
        CostReportDTO report = new CostCalculator().calculate(m.toTimeline(), catalog, NO_BROWSERS);
        JsonNode json = MAPPER.readTree(UsageProfilePage.toJson(UsageProfileGenerator.data("MyPlan", m.toTimeline(), report, catalog,
                graph(executionPlan(), m), SutInfoDTO.none())));

        assertEquals(set("plan", "pricesFetchedAt", "durationSec", "peakCpu", "peakMemGb", "peakDiskGb", "warnings",
                "alternatives", "timeline", "graph", "sut", "meta"), names(json));
        assertEquals(set("phases", "kinds", "objects"), names(json.get("meta")));
        assertEquals(Arrays.asList("COI-setup", "tjob-setup", "tjob-testexec", "tjob-teardown", "coi-teardown",
                "oversubscription"), texts(json.get("meta").get("phases")));
        assertEquals(Arrays.asList("VM", "CONTAINER", "BROWSER_SERVICE"), texts(json.get("meta").get("kinds")));
        assertEquals(Arrays.asList("compute", "storage", "browser"), texts(json.get("meta").get("objects")));
        assertEquals(set("t", "cpu", "memGb", "diskGb"), names(json.get("timeline")));
        assertEquals("unknown values are empty, not null", "{\"name\":\"\",\"url\":\"\",\"branch\":\"\"}", json.get("sut").toString());

        assertEquals(2, json.get("alternatives").size());
        for (JsonNode alternative : json.get("alternatives")) {
            assertEquals(set("id", "provider", "kind", "label", "region", "hourlyPrice", "total", "items", "reservations"),
                    names(alternative));
            assertEquals(set("object", "tjob", "phase", "cost"), names(alternative.get("items").get(0)));
            String reservations = "VM".equals(alternative.get("kind").asText())
                    ? "[{\"termYears\":1,\"payment\":\"NO_UPFRONT\",\"effectiveHourly\":0.5},"
                    + "{\"termYears\":3,\"payment\":\"ALL_UPFRONT\",\"effectiveHourly\":0.25}]" : "[]";
            assertEquals(reservations, alternative.get("reservations").toString());
        }

        JsonNode nodes = json.get("graph").get("nodes");
        assertEquals(set("id", "stage", "resources", "tests", "predecessors", "startSec", "setupSec", "execSec", "teardownSec",
                "peakCpu", "peakMemGb", "containers"), names(nodes.get(0)));
        assertEquals(set("name", "image", "peakCpu", "avgCpu", "peakMemGb", "avgMemGb", "layerGb", "imageGb", "volumeGb",
                "storageGb"), names(nodes.get(0).get("containers").get(0)));
        assertTrue("a TJob that was not measured", nodes.get(2).get("setupSec").isNull());
        assertEquals("[]", nodes.get(2).get("containers").toString());
    }

    @Test
    public void testAssembledPageHasNoPlaceholdersAndInlinesEverything() throws IOException {
        String out = new File(tmp.getRoot(), "page/usageprofile.html").getPath();
        new UsageProfileApi("MyPlan", TEST_PATH_INPUT + "usage.csv").setPrices(smallCatalog()).setExecutionPlan(TEST_PATH_INPUT + "executionplan.json").generate(out);
        String content = html(Paths.get(out));
        for (String placeholder : new String[]{"/*CSS*/", "/*DATA*/", "/*ECHARTS*/", "/*APP*/", "/*I18N*/", "/*ICONS*/", "/*FAVICON*/",
                "<!--HEADER_LOGO_SVG-->", "<!--FOOTER_SVG-->"}) {
            assertFalse(placeholder, content.contains(placeholder));
        }
        assertTrue(content.contains("app.title"));
        assertTrue(content.contains("<svg"));
        assertTrue(content.contains("https://giis.uniovi.es/"));
        assertTrue(embeddedJson(content).get("graph").get("nodes").size() == 3);
        int previous = -1;
        for (String script : PageResources.appScripts()) {
            String source = new String(Files.readAllBytes(Paths.get("src/main/resources/" + script)),
                    StandardCharsets.UTF_8).trim().replace("</script", "<\\/script");
            int at = content.indexOf(source);
            assertTrue(script + " is not inlined", at > previous);
            previous = at;
        }
    }

    @Test
    public void testUserDataRetainsPlaceholderTextAndEscapesScriptClosingTags() throws IOException {
        String out = new File(tmp.getRoot(), "page.html").getPath();
        String plan = "User /*ICONS*/ /*DATA*/ </script>";
        new UsageProfileApi(plan, TEST_PATH_INPUT + "usage.csv").setPrices(smallCatalog()).generate(out);
        String content = html(Paths.get(out));
        assertTrue(content.contains("User /*ICONS*/ /*DATA*/ <\\/script>"));
        assertEquals(plan, embeddedJson(content).get("plan").asText());
    }

    /** XML namespace identifiers of the inlined SVG logos: they are names, the browser never fetches them. */
    private static final String[] ALLOWED_URL_PREFIXES = {"https://giis.uniovi.es", "http://www.w3.org/",
        "http://purl.org/", "http://creativecommons.org/", "http://www.inkscape.org/", "http://sodipodi.sourceforge.net/"};

    @Test
    public void testTheProfileIsOneSingleFileWithNoExternalReferences() throws IOException {
        PriceCatalog catalog = PriceCatalog.builder().fetchedAt(1700000000000L).addVm(vm("P", "big", 4, 8, 3.6)).build();
        File outDir = new File(tmp.getRoot(), "single");
        String out = new File(outDir, "usageprofile.html").getPath();

        new UsageProfileApi("MyPlan", TEST_PATH_INPUT + "usage.csv").setPrices(catalog).setExecutionPlan(TEST_PATH_INPUT + "executionplan.json").generate(out);

        assertEquals("only the HTML file is written", 1, outDir.list().length);
        String page = html(Paths.get(out));
        // ECharts is third-party code with URLs in its comments and messages: check everything else
        int libStart = page.indexOf("Licensed to the Apache Software Foundation");
        int libEnd = page.indexOf("</script>", libStart);
        assertTrue(libStart >= 0 && libEnd > libStart);
        String own = (page.substring(0, libStart) + page.substring(libEnd)).replace("<img class=\"prov-icon\" src=\"${", "").replace("<img class=\"app-logo\" src=\"${", "");
        String[] forbidden = {"<script src", "<img ", "<iframe", "@import", "url(http", "url('http",
            "url(" + (char) 34 + "http", "fetch(", "XMLHttpRequest", "src=" + (char) 34, "import("};
        for (String reference : forbidden) {
            assertFalse("external reference found: " + reference, own.contains(reference));
        }
        // the only <link> is the page icon (the GIIS logo) embedded as a data URI: no other file is needed
        int links = 0;
        for (int i = own.indexOf("<link "); i >= 0; i = own.indexOf("<link ", i + 5)) {
            links++;
        }
        assertEquals("only the page icon", 1, links);
        String icon = "<link rel=\"icon\" type=\"image/svg+xml\" href=\"data:image/svg+xml;base64,";
        int iconAt = own.indexOf(icon);
        assertTrue("the page has the GIIS logo as icon", iconAt >= 0);
        String encoded = own.substring(iconAt + icon.length(), own.indexOf('"', iconAt + icon.length()));
        assertTrue(new String(java.util.Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8).startsWith("<svg"));
        for (int i = own.indexOf("http"); i >= 0; i = own.indexOf("http", i + 4)) {
            String rest = own.substring(i);
            assertTrue("unexpected URL: " + rest.substring(0, Math.min(70, rest.length())),
                    !(rest.startsWith("http://") || rest.startsWith("https://")) || isAllowedUrl(rest));
        }
    }

    private static boolean isAllowedUrl(String text) {
        for (String prefix : ALLOWED_URL_PREFIXES) {
            if (text.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
