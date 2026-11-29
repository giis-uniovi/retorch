/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import com.fasterxml.jackson.databind.JsonNode;
import giis.retorch.profiling.main.UsageProfileRequest;
import giis.retorch.profiling.main.UsageProfileApi;
import giis.retorch.profiling.usageprofile.dto.report.SutInfoDTO;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

import static giis.retorch.profiling.usageprofile.TestFixtures.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The optional logo of the application under test: reading and validation, detection, override and embedding in the page. */
public class AppIconTests {

    private static final String SVG = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><path fill=\"#222222\" d=\"M0 0\"/></svg>";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private Path write(String name, String content) throws IOException {
        Path file = tmp.getRoot().toPath().resolve(name);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    @Test
    public void testAValidSvgLosesItsPrologDoctypeAndLeadingCommentsAndIsOneLine() throws IOException {
        String svg = AppIcon.read(Paths.get(UsageProfilePageTests.APP_ICON));
        assertNotNull(svg);
        assertTrue(svg.startsWith("<svg "));
        assertTrue(svg.endsWith("</svg>"));
        assertFalse(svg.contains("<?xml") || svg.contains("<!DOCTYPE") || svg.contains("test logo"));
        assertFalse(svg.contains("\n"));
    }

    @Test
    public void testADoctypeWithAnInternalSubsetIsRemovedToo() throws IOException {
        Path file = write("a.svg", "﻿<?xml version=\"1.0\"?>\n<!DOCTYPE svg [\n<!ENTITY ns \"x\">\n]>\n" + SVG);
        assertEquals(SVG, AppIcon.read(file));
    }

    @Test
    public void testANonSvgFileIsIgnored() throws IOException {
        assertNull(AppIcon.read(write("html.svg", "<html><svg/></html>")));
        assertNull(AppIcon.read(write("text.svg", "not an image")));
        assertNull(AppIcon.read(write("empty.svg", "")));
        assertNull("a root that only starts like svg", AppIcon.read(write("other.svg", "<svgx/>")));
    }

    @Test
    public void testAFileOverTheLimitIsIgnored() throws IOException {
        StringBuilder big = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\"><!--");
        while (big.length() <= AppIcon.MAX_BYTES) {
            big.append("0123456789");
        }
        assertNull(AppIcon.read(write("big.svg", big.append("--></svg>").toString())));
        StringBuilder fits = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\"><!--");
        while (fits.length() < AppIcon.MAX_BYTES - 100) {
            fits.append("0123456789");
        }
        assertNotNull(AppIcon.read(write("fits.svg", fits.append("--></svg>").toString())));
    }

    @Test
    public void testAMissingFileOrADirectoryMeansNoIcon() throws IOException {
        assertNull(AppIcon.read(tmp.getRoot().toPath().resolve("missing.svg")));
        assertNull(AppIcon.read(tmp.getRoot().toPath()));
        assertNull(AppIcon.read(null));
    }

    @Test
    public void testTheIconIsLookedForInTheRetorchFolderOfTheWorkspace() throws IOException {
        Path file = write("ws/.retorch/app-icon.svg", SVG);
        Map<String, String> env = new HashMap<>();
        env.put("WORKSPACE", file.getParent().getParent().toString());
        assertEquals(file, AppIcon.detect(env));
        assertEquals(SVG, AppIcon.read(AppIcon.detect(env)));
        assertEquals("without WORKSPACE it is the current directory", Paths.get(".").resolve(".retorch/app-icon.svg"),
                AppIcon.detect(Collections.<String, String>emptyMap()));
        assertEquals(giis.retorch.profiling.shared.ProfilingUtil.workspace(env).resolve(AppIcon.RELATIVE_PATH), AppIcon.detect(env));
    }

    @Test
    public void testTheGeneratorEmbedsTheAppKeyOnlyWhenThereIsAnIcon() throws IOException {
        JsonNode with = MAPPER.readTree(PageResources.icons(new TreeSet<String>(), new TreeSet<String>(), SVG));
        assertEquals(SVG, with.get("app").asText());
        assertEquals(set("providers", "kinds", "app"), names(with));
        for (String none : new String[]{null, "", "  "}) {
            assertEquals("{\"providers\":{},\"kinds\":{}}", PageResources.icons(new TreeSet<String>(), new TreeSet<String>(), none));
        }
    }

    @Test
    public void testThePageCarriesTheIconInTheIconsBlockAndNotInTheData() throws IOException {
        String out = new File(tmp.getRoot(), "page/with.html").getPath();
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"><title>a</title><script>x</script></svg>";
        new UsageProfileGenerator().generate(UsageProfileGenerator.data("P", timeline(), new giis.retorch.profiling.usageprofile.cost.CostCalculator()
                .calculate(timeline(), smallCatalog(), NO_BROWSERS), smallCatalog(), null, SutInfoDTO.none()), svg, Paths.get(out));
        String page = html(Paths.get(out));
        assertFalse(page.contains("/*ICONS*/"));
        assertTrue("escaped like the rest of the page", page.contains("<title>a<\\/title><script>x<\\/script><\\/svg>"));
        assertFalse(embeddedJson(page).toString().contains("<svg"));
        assertFalse(embeddedJson(page).get("sut").has("app"));
    }

    @Test
    public void testThePageWithoutIconHasNoAppKeyAndNoPlaceholder() throws IOException {
        String out = new File(tmp.getRoot(), "page/without.html").getPath();
        new UsageProfileApi().generate(UsageProfileRequest.builder("MyPlan", DATA + "usage.csv", out).prices(smallCatalog())
                .appIcon(tmp.getRoot().toPath().resolve("no-such.svg")).build());
        String page = html(Paths.get(out));
        assertFalse(page.contains("/*ICONS*/"));
        assertFalse(iconsBlock(page).contains("\"app\":"));
    }

    @Test
    public void testTheRequestOverrideIsEmbeddedAndAnInvalidOneIsIgnored() throws IOException {
        String out = new File(tmp.getRoot(), "page/override.html").getPath();
        Path good = write("logo/mine.svg", "<?xml version=\"1.0\"?>\n" + SVG);
        new UsageProfileApi().generate(UsageProfileRequest.builder("MyPlan", DATA + "usage.csv", out).prices(smallCatalog())
                .appIcon(good).build());
        assertTrue(iconsBlock(html(Paths.get(out))).contains("\"app\":\"" + SVG.replace("\"", "\\\"").replace("</", "<\\/") + "\""));

        Path bad = write("logo/bad.svg", "<html/>");
        new UsageProfileApi().generate(UsageProfileRequest.builder("MyPlan", DATA + "usage.csv", out).prices(smallCatalog())
                .appIcon(bad).build());
        assertFalse(iconsBlock(html(Paths.get(out))).contains("\"app\":"));
    }

    /** The JSON of the icons block of a page. */
    private static String iconsBlock(String page) {
        String open = "<script type=\"application/json\" id=\"icons\">";
        int start = page.indexOf(open) + open.length();
        return page.substring(start, page.indexOf("</script>", start));
    }

    private static java.util.Set<String> names(JsonNode node) {
        java.util.Set<String> names = new TreeSet<>();
        java.util.Iterator<String> it = node.fieldNames();
        while (it.hasNext()) {
            names.add(it.next());
        }
        return names;
    }
}
