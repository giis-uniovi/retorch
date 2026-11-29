/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.shared.ProfilingUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The optional logo of the application under test, shown in the header of the usage profile. It is the file
 * {@value #RELATIVE_PATH} of the tested project (the Jenkins workspace), or the file given explicitly. Anything wrong with
 * the file (missing, too big, not an SVG, unreadable) means no logo: it is ignored with a warning and never fails the build.
 */
public final class AppIcon {

    /** Where the tested project keeps its logo, relative to its workspace. */
    public static final String RELATIVE_PATH = ".retorch/app-icon.svg";
    /** Largest accepted file, in bytes. */
    public static final long MAX_BYTES = 200L * 1024;

    private static final Logger log = LoggerFactory.getLogger(AppIcon.class);
    private static final Pattern ROOT = Pattern.compile("^<svg[\\s>/]");

    private AppIcon() {
    }

    /** The logo file of the workspace given by the environment ({@code WORKSPACE} or the current directory). */
    public static Path detect(Map<String, String> env) {
        return ProfilingUtil.workspace(env).resolve(RELATIVE_PATH);
    }

    /** The SVG text of the logo of the current workspace, or null when there is none or it is not valid. */
    public static String detectAndRead() {
        return read(detect(System.getenv()));
    }

    /**
     * The SVG text of the file, without XML prolog, DOCTYPE and leading comments and on one line, ready to embed in the page; null
     * (with a warning, or only an info message when the file does not exist) when there is no valid logo.
     */
    public static String read(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            log.info("No application logo at {}", file);
            return null;
        }
        try {
            if (Files.size(file) > MAX_BYTES) {
                log.warn("Ignoring the application logo {}: it is bigger than {} KB", file, MAX_BYTES / 1024);
                return null;
            }
            String svg = clean(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            if (svg == null) {
                log.warn("Ignoring the application logo {}: it is not an SVG file", file);
            }
            return svg;
        } catch (IOException e) {
            log.warn("Ignoring the application logo {}: it cannot be read ({})", file, e.getMessage());
            return null;
        }
    }

    /** The text from the root {@code <svg>} element on, in one line, or null if the root element is not {@code svg}. */
    static String clean(String text) {
        String svg = SvgText.clean(text);
        return ROOT.matcher(svg).find() ? svg : null;
    }
}
