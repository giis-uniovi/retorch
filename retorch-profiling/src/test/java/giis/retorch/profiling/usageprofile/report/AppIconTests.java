/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.main.UsageProfileApi;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;

import static giis.retorch.profiling.Base.MAPPER;
import static giis.retorch.profiling.Base.TEST_PATH_INPUT;
import static giis.retorch.profiling.Base.embeddedJson;
import static giis.retorch.profiling.Base.html;
import static giis.retorch.profiling.Base.logged;
import static giis.retorch.profiling.Base.scriptBlock;
import static giis.retorch.profiling.Base.smallCatalog;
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

    /** Without the byte order mark, the prolog, the doctype (also with an internal subset) and the leading comments. */
    @Test
    public void testAValidSvgIsOneLineThatStartsInItsRoot() throws IOException {
        Path file = write("a.svg", "\uFEFF<?xml version=\"1.0\"?>\n<!-- a\nlogo --><!DOCTYPE svg [\n<!ENTITY ns \"x\">\n]>\n" + SVG + "\n");
        assertEquals(SVG, AppIcon.read(file));
        String svg = AppIcon.read(Paths.get(UsageProfilePageTests.APP_ICON));
        assertTrue(svg, svg.startsWith("<svg xmlns=") && svg.endsWith("</svg>") && !svg.contains("\n"));

        // only the white space with a line break is collapsed
        String[][] lines = {{"a\n  b", "a b"}, {"a\rb", "a b"}, {"a  b", "a  b"}, {"a\t", "a\t"}};
        for (String[] line : lines) {
            assertEquals(line[1], SvgText.oneLine(line[0]));
        }
    }

    @Test
    public void testAFileThatIsNotASmallSvgIsIgnored() throws IOException {
        for (String text : new String[]{"<html><svg/></html>", "not an image", "", "<svgx/>"}) {
            Path file = write("other.svg", text);
            assertEquals(text, Arrays.asList("Ignoring the application logo " + file + ": it is not an SVG file"),
                    logged(AppIcon.class, () -> assertNull(AppIcon.read(file))));
        }
        char[] filler = new char[(int) AppIcon.MAX_BYTES - "<svg></svg>".length()];
        Arrays.fill(filler, 'x');
        String biggest = "<svg>" + new String(filler) + "</svg>";
        Path file = write("big.svg", biggest);
        assertEquals("nothing to report", Collections.emptyList(), logged(AppIcon.class, () -> assertNotNull(AppIcon.read(file))));
        assertNull("one byte over the limit", AppIcon.read(write("big.svg", biggest + "\n")));
        for (Path missing : new Path[]{null, tmp.getRoot().toPath(), tmp.getRoot().toPath().resolve("missing.svg")}) {
            assertNull(AppIcon.read(missing));
        }
    }

    @Test
    public void testTemplateMarkersInAnIconRemainLiteral() throws IOException {
        String svg = "<svg><title>/*DATA*/ $1 \\ /*ICONS*/</title><script>x</script></svg>";
        String plan = "/*APP*/ $1 \\ </script>";
        Path page = tmp.getRoot().toPath().resolve("markers.html");
        new UsageProfileApi(plan, TEST_PATH_INPUT + "usage.csv").setPrices(smallCatalog())
                .setAppIcon(write("markers.svg", svg)).generate(page.toString());

        String report = html(page);
        assertEquals(svg, MAPPER.readTree(scriptBlock(report, "icons")).get("app").asText());
        assertEquals(plan, embeddedJson(report).get("plan").asText());
        assertTrue(MAPPER.readTree(scriptBlock(report, "i18n")).has("en"));
    }

    /** The logo of the workspace, or the given one instead of it; an invalid one leaves the page without logo. */
    @Test
    public void testThePageHasTheLogoOfTheWorkspaceOrTheGivenOne() throws IOException {
        Path workspace = write("ws/.retorch/app-icon.svg", "<svg><title>workspace</title><script>x</script></svg>").getParent().getParent();
        Path given = write("logo/mine.svg", "<?xml version=\"1.0\"?>\n" + SVG);
        Path bad = write("logo/bad.svg", "<html/>");
        assertEquals(Paths.get("./.retorch/app-icon.svg"), AppIcon.detect(Collections.emptyMap()));

        Path page = tmp.getRoot().toPath().resolve("page.html");
        UsageProfileApi api = new UsageProfileApi("MyPlan", TEST_PATH_INPUT + "usage.csv").setPrices(smallCatalog())
                .setEnvironment(Collections.singletonMap("WORKSPACE", workspace.toString()));
        api.generate(page.toString());
        assertTrue("escaped like the rest of the page", scriptBlock(html(page), "icons")
                .endsWith(",\"app\":\"<svg><title>workspace<\\/title><script>x<\\/script><\\/svg>\"}"));
        assertFalse("not in the data", embeddedJson(html(page)).toString().contains("<svg"));

        api.setAppIcon(given).generate(page.toString());
        assertTrue(scriptBlock(html(page), "icons").endsWith("\"app\":\"" + SVG.replace("\"", "\\\"").replace("</", "<\\/") + "\"}"));
        api.setAppIcon(bad).generate(page.toString());
        assertFalse(scriptBlock(html(page), "icons").contains("\"app\":"));
    }
}
