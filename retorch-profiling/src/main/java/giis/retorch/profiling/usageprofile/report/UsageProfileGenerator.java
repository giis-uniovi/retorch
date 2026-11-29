/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.usageprofile.dto.cost.AlternativeDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostReportDTO;
import giis.retorch.profiling.usageprofile.dto.measurement.TimelineSeriesDTO;
import giis.retorch.profiling.usageprofile.dto.plan.ExecutionGraphDTO;
import giis.retorch.profiling.usageprofile.dto.report.SutInfoDTO;
import giis.retorch.profiling.usageprofile.dto.report.UsageProfileDTO;
import giis.retorch.profiling.usageprofile.measurement.Load;
import giis.retorch.profiling.usageprofile.measurement.Slice;
import giis.retorch.profiling.usageprofile.measurement.Timeline;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Writes the interactive usage profile: a single self-contained HTML file (data and Apache ECharts are inlined, so
 * it opens offline from any browser) with the measured usage and the cost of every deployment alternative.
 */
public class UsageProfileGenerator {

    private static final int MAX_TIMELINE_POINTS = 600;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String DIR = "usageprofile/";
    private static final String SCRIPT_END = "</script";
    private static final String SCRIPT_END_ESCAPED = "<\\/script";
    /** The list of the page scripts, one file of {@code js/} per line, in the order they are concatenated (blank lines and # comments ignored). */
    static final String SCRIPT_LIST = DIR + "js/scripts.txt";

    /** Provider label to icon file mapping and kind to icon file mapping, relative to the page resources (see {@link #icons}). */
    static final String PROVIDER_ICONS = "providers/icons.txt";
    static final String KIND_ICONS = "kinds/icons.txt";

    /** The languages of the page: one {@code i18n/<language>.json} each, with the same keys as English (a test checks it). */
    static final List<String> LANGUAGES = Collections.unmodifiableList(Arrays.asList("es", "en", "fr", "de"));

    /**
     * @param planName name shown in the usage profile title
     * @param timeline measured usage of the execution
     * @param report   cost of every alternative for that execution
     * @param catalog  prices used (only its date is shown)
     * @param graph    execution graph of the TJobs, or null when there is no execution plan
     * @param output   file to write, e.g. {@code usageprofile.html}
     */
    public void generate(String planName, Timeline timeline, CostReportDTO report, PriceCatalog catalog,
                         ExecutionGraphDTO graph, Path output) throws IOException {
        generate(planName, timeline, report, catalog, graph, SutInfoDTO.none(), output);
    }

    /** Same as above, adding the SUT and branch shown in the header ({@link SutInfoDTO#none()} when unknown). */
    public void generate(String planName, Timeline timeline, CostReportDTO report, PriceCatalog catalog,
                         ExecutionGraphDTO graph, SutInfoDTO sut, Path output) throws IOException {
        generate(planName, timeline, report, catalog, graph, sut, null, output);
    }

    /**
     * Same as above, adding the logo of the application under test shown in the header: the text of an SVG already read and
     * validated by {@link AppIcon}, or null/blank for no logo. It goes in the icons block, never in the data of the page.
     */
    public void generate(String planName, Timeline timeline, CostReportDTO report, PriceCatalog catalog,
                         ExecutionGraphDTO graph, SutInfoDTO sut, String appIconSvg, Path output) throws IOException {
        UsageProfileDTO data = new UsageProfileDTO(planName, catalog.fetchedAtEpochMs, report, sample(timeline), graph, sut);
        // the JSON goes last: it is user data and must never be scanned for placeholders
        String html = resource(DIR + "usageprofile.html")
                .replace("/*CSS*/", resource(DIR + "usageprofile.css"))
                .replace("<!--HEADER_LOGO_SVG-->", resource(DIR + "giis-logo.svg"))
                .replace("<!--FOOTER_SVG-->", resource(DIR + "giis-footer.svg"))
                .replace("/*FAVICON*/", favicon())
                .replace("/*ECHARTS*/", inlineScript(resource(DIR + "echarts.min.js")))
                .replace("/*APP*/", inlineScript(appScript()))
                .replace("/*I18N*/", translations().replace("</", "<\\/"))
                .replace("/*ICONS*/", icons(valuesOf(report, false), valuesOf(report, true), appIconSvg).replace("</", "<\\/"))
                .replace("/*DATA*/", toJson(data).replace("</", "<\\/"));
        if (output.getParent() != null) {
            Files.createDirectories(output.getParent());
        }
        Files.write(output, html.getBytes(StandardCharsets.UTF_8));
    }

    private static String inlineScript(String script) {
        return script.replace(SCRIPT_END, SCRIPT_END_ESCAPED);
    }

    /** The page scripts listed in {@code js/scripts.txt}, as classpath resource names, in order (one script, one global scope). */
    static List<String> appScripts() throws IOException {
        List<String> names = new ArrayList<>();
        for (String line : resource(SCRIPT_LIST).split("\\R")) {
            String name = line.trim();
            if (!name.isEmpty() && !name.startsWith("#")) {
                names.add(DIR + "js/" + name);
            }
        }
        return names;
    }

    private static String appScript() throws IOException {
        StringBuilder all = new StringBuilder();
        for (String name : appScripts()) {
            all.append(resource(name)).append('\n');
        }
        return all.toString();
    }

    /** The translations of every language in one JSON object {@code {"es":{...},"en":{...},...}}, read by the page from #i18n. */
    static String translations() throws IOException {
        StringBuilder json = new StringBuilder("{");
        for (String language : LANGUAGES) {
            if (json.length() > 1) {
                json.append(',');
            }
            json.append('"').append(language).append("\":").append(resource(DIR + "i18n/" + language + ".json").trim());
        }
        return json.append('}').toString();
    }

    /** The values of the alternatives (their providers or their kinds), sorted. */
    private static Set<String> valuesOf(CostReportDTO report, boolean kinds) {
        Set<String> values = new TreeSet<>();
        for (AlternativeDTO alternative : report.alternatives) {
            values.add(kinds ? alternative.kind.name() : alternative.provider);
        }
        return values;
    }

    /**
     * The icons of the page in one JSON object {@code {"providers":{"<provider>":"<svg>"},"kinds":{"<kind>":"<svg>"}}}, read by
     * the page from #icons. The mappings are {@code providers/icons.txt} and {@code kinds/icons.txt}; a provider or kind without
     * a line has no icon; the XML prolog and the DOCTYPE are removed from the SVG and its line breaks collapsed. Only the given
     * providers and kinds are included, so unused icons cost nothing.
     */
    static String icons(Set<String> providers, Set<String> kinds) throws IOException {
        return icons(providers, kinds, null);
    }

    /** As above, plus the key {@code "app"} with the logo of the application under test, only when {@code appSvg} is not blank. */
    static String icons(Set<String> providers, Set<String> kinds, String appSvg) throws IOException {
        ObjectNode json = MAPPER.createObjectNode();
        json.set("providers", iconSet(providers, PROVIDER_ICONS));
        json.set("kinds", iconSet(kinds, KIND_ICONS));
        if (appSvg != null && !appSvg.trim().isEmpty()) {
            json.put("app", appSvg.trim());
        }
        return json.toString();
    }

    private static ObjectNode iconSet(Set<String> names, String list) throws IOException {
        ObjectNode set = MAPPER.createObjectNode();
        Map<String, String> files = iconFiles(list);
        for (String name : names) {
            if (files.containsKey(name)) {
                set.put(name, inlineSvg(resource(DIR + list.substring(0, list.lastIndexOf('/') + 1) + files.get(name))));
            }
        }
        return set;
    }

    /** The name -> icon file mapping of an icon list such as {@link #PROVIDER_ICONS} (blank lines and # comments ignored). */
    static Map<String, String> iconFiles(String list) throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        for (String line : resource(DIR + list).split("\\R")) {
            String entry = line.trim();
            int eq = entry.lastIndexOf('=');
            if (!entry.isEmpty() && !entry.startsWith("#") && eq > 0) {
                files.put(entry.substring(0, eq).trim(), entry.substring(eq + 1).trim());
            }
        }
        return files;
    }

    private static String inlineSvg(String svg) {
        return SvgText.oneLine(svg.replaceAll("<\\?xml[^>]*\\?>", "").replaceAll("(?s)<!DOCTYPE[^>]*>", "").trim());
    }

    static String toJson(UsageProfileDTO data) throws IOException {
        return MAPPER.writeValueAsString(data);
    }

    /** Total CPU/memory/global disk (shared images once) per second, averaged into at most {@value #MAX_TIMELINE_POINTS} points. */
    private static TimelineSeriesDTO sample(Timeline timeline) {
        List<Slice> slices = timeline.slices;
        int bucket = Math.max(1, (int) Math.ceil(slices.size() / (double) MAX_TIMELINE_POINTS));
        List<Integer> t = new ArrayList<>();
        List<Double> cpu = new ArrayList<>();
        List<Double> mem = new ArrayList<>();
        List<Double> disk = new ArrayList<>();
        for (int from = 0; from < slices.size(); from += bucket) {
            int to = Math.min(slices.size(), from + bucket);
            double c = 0;
            double m = 0;
            double d = 0;
            for (Slice slice : slices.subList(from, to)) {
                for (Load l : slice.loads) {
                    c += l.cpu;
                    m += l.memGb;
                }
                d += slice.globalDiskGb;
            }
            int n = to - from;
            t.add(from);
            cpu.add(round(c / n));
            mem.add(round(m / n));
            disk.add(round(d / n));
        }
        return new TimelineSeriesDTO(t, cpu, mem, disk);
    }

    private static double round(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    /** The GIIS logo as the page icon: Base64 of the SVG, embedded in a data URI so the page needs no other file. */
    private static String favicon() throws IOException {
        return Base64.getEncoder().encodeToString(resource(DIR + "giis-logo.svg").getBytes(StandardCharsets.UTF_8));
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = UsageProfileGenerator.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IOException("Resource not found on the classpath: " + name);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
