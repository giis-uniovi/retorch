/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Text helpers for the SVG icons embedded in the page. */
final class SvgText {

    private static final Pattern PROLOG = Pattern.compile("^<\\?xml.*?\\?>", Pattern.DOTALL);
    private static final Pattern COMMENT = Pattern.compile("^<!--.*?-->", Pattern.DOTALL);
    /** The DOCTYPE, with its optional internal subset in brackets (which may contain {@code >}). */
    private static final Pattern DOCTYPE = Pattern.compile("^<!DOCTYPE[^\\[>]*(\\[.*?\\]\\s*)?>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private SvgText() {
    }

    /**
     * The text from the root element on, in one line: without BOM, XML prolog, DOCTYPE and leading comments. It is the only
     * cleaning of SVG text, used by the application logo and by the icons of the page.
     */
    static String clean(String text) {
        String rest = text.startsWith("\uFEFF") ? text.substring(1) : text;
        boolean stripped = true;
        while (stripped) {
            rest = rest.trim();
            stripped = false;
            for (Pattern leading : new Pattern[]{PROLOG, COMMENT, DOCTYPE}) {
                Matcher m = leading.matcher(rest);
                if (m.find()) {
                    rest = rest.substring(m.end());
                    stripped = true;
                }
            }
        }
        return oneLine(rest);
    }

    /**
     * The text with every run of whitespace that contains a line break replaced by one space (other whitespace is kept).
     * One linear pass, so a long run of spaces cannot make the cost grow badly as a backtracking regular expression can.
     */
    static String oneLine(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            if (!Character.isWhitespace(text.charAt(i))) {
                out.append(text.charAt(i));
                i++;
            } else {
                int end = i;
                boolean lineBreak = false;
                while (end < text.length() && Character.isWhitespace(text.charAt(end))) {
                    lineBreak |= text.charAt(end) == '\n' || text.charAt(end) == '\r';
                    end++;
                }
                out.append(lineBreak ? " " : text.substring(i, end));
                i = end;
            }
        }
        return out.toString();
    }
}
