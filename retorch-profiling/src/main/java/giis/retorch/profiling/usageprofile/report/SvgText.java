/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

/** Text helpers for the SVG icons embedded in the page. */
final class SvgText {

    private SvgText() {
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
