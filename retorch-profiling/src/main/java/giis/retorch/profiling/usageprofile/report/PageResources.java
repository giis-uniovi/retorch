/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import com.fasterxml.jackson.databind.node.ObjectNode;
import giis.retorch.profiling.shared.JsonUtil;
import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.shared.ResourceUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The static parts of the usage profile page (scripts, translations, icons, favicon), read from the classpath resources. */
final class PageResources {

    static final String DIR = "usageprofile/";
    private static final String SCRIPT_END = "</script";
    private static final String SCRIPT_END_ESCAPED = "<\\/script";
    /** The list of the page scripts, one file of {@code js/} per line, in the order they are concatenated (blank lines and # comments ignored). */
    static final String SCRIPT_LIST = DIR + "js/scripts.txt";

    /** Provider label to icon file mapping and kind to icon file mapping, relative to the page resources (see {@link #icons}). */
    static final String PROVIDER_ICONS = "providers/icons.txt";
    static final String KIND_ICONS = "kinds/icons.txt";

    /** The languages of the page: one {@code i18n/<language>.json} each, with the same keys as English (a test checks it). */
    static final List<String> LANGUAGES = Collections.unmodifiableList(Arrays.asList("es", "en", "fr", "de"));

    private PageResources() {
    }

    /** The script text made safe to inline in a {@code <script>} element. */
    static String inlineScript(String script) {
        return script.replace(SCRIPT_END, SCRIPT_END_ESCAPED);
    }

    /** The page scripts listed in {@code js/scripts.txt}, as classpath resource names, in order (one script, one global scope). */
    static List<String> appScripts() throws IOException {
        List<String> names = new ArrayList<>();
        for (String line : ResourceUtil.read(SCRIPT_LIST).split("\\R")) {
            String name = line.trim();
            if (!name.isEmpty() && !name.startsWith("#")) {
                names.add(DIR + "js/" + name);
            }
        }
        return names;
    }

    /** All the page scripts concatenated. */
    static String appScript() throws IOException {
        StringBuilder all = new StringBuilder();
        for (String name : appScripts()) {
            all.append(ResourceUtil.read(name)).append('\n');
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
            json.append('"').append(language).append("\":").append(ResourceUtil.read(DIR + "i18n/" + language + ".json").trim());
        }
        return json.append('}').toString();
    }

    /**
     * The icons of the page in one JSON object {@code {"providers":{"<provider>":"<svg>"},"kinds":{"<kind>":"<svg>"}}}, read by
     * the page from #icons, plus the key {@code "app"} with the logo of the application under test, only when {@code appSvg} is
     * not blank. The mappings are {@code providers/icons.txt} and {@code kinds/icons.txt}; a provider or kind without a line has
     * no icon; every SVG is cleaned by {@link SvgText#clean}. Only the given providers and kinds are included, so unused icons
     * cost nothing.
     */
    static String icons(Set<String> providers, Set<String> kinds, String appSvg) throws IOException {
        ObjectNode json = JsonUtil.mapper().createObjectNode();
        json.set("providers", iconSet(providers, PROVIDER_ICONS));
        json.set("kinds", iconSet(kinds, KIND_ICONS));
        if (!ProfilingUtil.isBlank(appSvg)) {
            json.put("app", appSvg.trim());
        }
        return json.toString();
    }

    private static ObjectNode iconSet(Set<String> names, String list) throws IOException {
        ObjectNode set = JsonUtil.mapper().createObjectNode();
        Map<String, String> files = iconFiles(list);
        for (String name : names) {
            if (files.containsKey(name)) {
                set.put(name, SvgText.clean(ResourceUtil.read(DIR + list.substring(0, list.lastIndexOf('/') + 1) + files.get(name))));
            }
        }
        return set;
    }

    /** The name -> icon file mapping of an icon list such as {@link #PROVIDER_ICONS} (blank lines and # comments ignored). */
    static Map<String, String> iconFiles(String list) throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        for (String line : ResourceUtil.read(DIR + list).split("\\R")) {
            String entry = line.trim();
            int eq = entry.lastIndexOf('=');
            if (!entry.isEmpty() && !entry.startsWith("#") && eq > 0) {
                files.put(entry.substring(0, eq).trim(), entry.substring(eq + 1).trim());
            }
        }
        return files;
    }

    /** The GIIS logo as the page icon: Base64 of the SVG, embedded in a data URI so the page needs no other file. */
    static String favicon() throws IOException {
        return Base64.getEncoder().encodeToString(ResourceUtil.read(DIR + "giis-logo.svg").getBytes(StandardCharsets.UTF_8));
    }
}
