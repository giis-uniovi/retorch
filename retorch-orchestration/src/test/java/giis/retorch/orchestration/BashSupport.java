/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Locating bash and translating paths for the tests that run the generated scripts. */
final class BashSupport {

    private BashSupport() {
    }

    /** Git Bash when it is installed (on Windows the first bash of the PATH may be WSL, which has other paths), else bash. */
    static String bash() {
        for (String candidate : new String[] {"C:/Program Files/Git/bin/bash.exe", "C:/Program Files/Git/usr/bin/bash.exe"}) {
            if (new File(candidate).isFile()) {
                return candidate;
            }
        }
        return "bash";
    }

    static boolean bashAvailable() {
        try {
            Process p = new ProcessBuilder(bash(), "-c", "exit 0").redirectErrorStream(true).start();
            return p.waitFor(30, TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Runs a script with bash in the workspace and fails with its output if it does not end with 0.
     *
     * @param environment variables added to the current ones; a null value removes the variable
     */
    static void run(Path workspace, Map<String, String> environment, String script, String... args) throws Exception {
        List<String> command = new ArrayList<>(Arrays.asList(bash(), script));
        command.addAll(Arrays.asList(args));
        ProcessBuilder pb = new ProcessBuilder(command).directory(workspace.toFile()).redirectErrorStream(true);
        environment.forEach((name, value) -> {
            if (value == null) {
                pb.environment().remove(name);
            } else {
                pb.environment().put(name, value);
            }
        });
        Path log = Files.createTempFile("bash", ".log");
        try {
            Process p = pb.redirectOutput(log.toFile()).start();
            assertTrue(p.waitFor(60, TimeUnit.SECONDS));
            assertEquals(GenericUtils.read(log), 0, p.exitValue());
        } finally {
            Files.delete(log);
        }
    }

    /** The path as the bash of this machine understands it: /c/dir (Git Bash), /mnt/c/dir (WSL) or C:/dir. */
    static String posix(Path p) throws Exception {
        String s = p.toAbsolutePath().toString().replace('\\', '/');
        if (!s.matches("^[A-Za-z]:.*")) {
            return s;
        }
        String drive = Character.toString(Character.toLowerCase(s.charAt(0)));
        for (String candidate : new String[] {"/" + drive + s.substring(2), "/mnt/" + drive + s.substring(2), s}) {
            Process check = new ProcessBuilder(bash(), "-c", "test -d '" + candidate + "'").start();
            if (check.waitFor(30, TimeUnit.SECONDS) && check.exitValue() == 0) {
                return candidate;
            }
        }
        return s;
    }
}
