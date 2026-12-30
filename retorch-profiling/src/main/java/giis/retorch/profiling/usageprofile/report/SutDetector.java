/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.report.SutInfoDTO;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Finds the system under test (SUT) and branch of an execution: from the Jenkins environment ({@code GIT_URL},
 * {@code BRANCH_NAME}/{@code GIT_BRANCH}) or, when missing, from the git metadata of the workspace. The URL is always a
 * plain {@code https://} address without credentials (so it is safe to embed in the page); unknown values are empty.
 */
public final class SutDetector {
    private static final String REMOTE_ORIGIN = "[remote \"origin\"]";
    private static final String HEAD_PREFIX = "ref: refs/heads/";
    private static final String HTTPS = "https://";
    private static final String[] SCHEMES = {"ssh://", "git://", "http://", HTTPS};

    private SutDetector() {
    }

    /** From the given environment and its workspace (the {@code WORKSPACE} variable or the current directory); never reads {@code System}. */
    public static SutInfoDTO detect(Map<String, String> env) {
        return detect(env, ProfilingUtil.workspace(env));
    }

    public static SutInfoDTO detect(Map<String, String> env, Path workspace) {
        Path git = workspace.resolve(".git");
        String remote = ProfilingUtil.trimToNull(env.get("GIT_URL"));
        String url = normalizeUrl(remote == null ? remoteUrl(git.resolve("config")) : remote);
        String branch = ProfilingUtil.firstNonBlank(env.get("BRANCH_NAME"), stripRemote(env.get("GIT_BRANCH")));
        if (branch.isEmpty()) {
            branch = headBranch(git.resolve("HEAD"));
        }
        return new SutInfoDTO(nameOf(url), url, branch);
    }

    private static String stripRemote(String branch) {
        return branch != null && branch.startsWith("origin/") ? branch.substring("origin/".length()) : branch;
    }

    /** {@code git@host:org/repo.git}, {@code ssh://git@host/org/repo.git} and {@code https://user:token@host/org/repo.git} -> {@code https://host/org/repo}. */
    static String normalizeUrl(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        // user@host:path, the short form of the ssh addresses
        String u = withHttps(raw.trim().replaceFirst("^[\\w.-]+@([\\w.-]+):(.+)$", HTTPS + "$1/$2"));
        if (u == null) {
            return "";
        }
        String rest = u.substring(HTTPS.length());
        int slash = rest.indexOf('/');
        String host = slash < 0 ? rest : rest.substring(0, slash);
        String path = slash < 0 ? "" : rest.substring(slash);
        host = host.substring(host.lastIndexOf('@') + 1).replaceFirst(":\\d+$", "");
        return host.isEmpty() ? "" : HTTPS + host + stripGitSuffix(path);
    }

    /** The URL with its scheme (ssh, git, http or https) replaced by https, or null if it has another scheme or none. */
    private static String withHttps(String u) {
        for (String scheme : SCHEMES) {
            if (u.startsWith(scheme)) {
                return HTTPS + u.substring(scheme.length());
            }
        }
        return null;
    }

    /** Removes the trailing slashes and then a {@code .git} suffix. */
    private static String stripGitSuffix(String path) {
        int end = path.length();
        while (end > 0 && path.charAt(end - 1) == '/') {
            end--;
        }
        String p = path.substring(0, end);
        return p.endsWith(".git") ? p.substring(0, p.length() - ".git".length()) : p;
    }

    private static String nameOf(String url) {
        return url.isEmpty() ? "" : url.substring(url.lastIndexOf('/') + 1);
    }

    private static String remoteUrl(Path gitConfig) {
        List<String> lines = readLines(gitConfig);
        boolean inOrigin = false;
        for (String line : lines) {
            String l = line.trim();
            if (l.startsWith("[")) {
                inOrigin = l.equals(REMOTE_ORIGIN);
            } else if (inOrigin) {
                int equals = l.indexOf('=');
                if (equals >= 0 && l.substring(0, equals).trim().equalsIgnoreCase("url")) {
                    return l.substring(equals + 1).trim();
                }
            }
        }
        return "";
    }

    private static String headBranch(Path head) {
        for (String line : readLines(head)) {
            if (line.startsWith(HEAD_PREFIX)) {
                return line.substring(HEAD_PREFIX.length()).trim();
            }
        }
        return "";
    }

    private static List<String> readLines(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : Collections.emptyList();
        } catch (IOException e) {
            return Collections.emptyList();
        }
    }
}
