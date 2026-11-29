/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.shared;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Small helpers shared by the packages of the profiling module (text, lists, numbers, workspace). */
public final class ProfilingUtil {

    private ProfilingUtil() {
        throw new IllegalStateException("Utility class");
    }

    /** True if the text is null or has only whitespace. */
    public static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }

    /** The trimmed text, or null if it is null or blank. */
    public static String trimToNull(String text) {
        return isBlank(text) ? null : text.trim();
    }

    /** The first of the values that is not blank, trimmed; an empty string if there is none. */
    public static String firstNonBlank(String... values) {
        for (String v : values) {
            if (!isBlank(v)) {
                return v.trim();
            }
        }
        return "";
    }

    /** The text in lower case, independent of the default locale. */
    public static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }

    /** An unmodifiable copy of the list; a null list gives an empty one. */
    public static <T> List<T> immutableCopy(List<T> list) {
        return list == null ? Collections.<T>emptyList() : Collections.unmodifiableList(new ArrayList<>(list));
    }

    /** The value rounded to {@code decimals} decimals. */
    public static double round(double value, int decimals) {
        double scale = Math.pow(10, decimals);
        return Math.round(value * scale) / scale;
    }

    /** Two decimals at most, without trailing zeros: 2.0 -> "2", 1.456 -> "1.46". */
    public static String fmt(double value) {
        double r = round(value, 2);
        return r == Math.rint(r) ? String.valueOf((long) r) : String.valueOf(r);
    }

    /** "westeurope, northeurope" -> [westeurope, northeurope]: comma separated values, trimmed, blanks ignored. */
    public static List<String> splitCsv(String values) {
        List<String> result = new ArrayList<>();
        for (String v : values == null ? new String[0] : values.split(",")) {
            if (!isBlank(v)) {
                result.add(v.trim());
            }
        }
        return result;
    }

    /** A number from a text such as {@code "8 GiB"} or {@code "1,024 GiB"} (unit and thousands separators dropped), or {@code fallback}. */
    public static double parseNumber(String text, double fallback) {
        if (text == null) {
            return fallback;
        }
        try {
            return Double.parseDouble(text.replace("GiB", "").replace(",", "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** The workspace of the execution: the {@code WORKSPACE} variable (Jenkins) or the current directory. */
    public static Path workspace(Map<String, String> env) {
        String workspace = env.get("WORKSPACE");
        return Paths.get(workspace == null || workspace.isEmpty() ? "." : workspace);
    }
}
