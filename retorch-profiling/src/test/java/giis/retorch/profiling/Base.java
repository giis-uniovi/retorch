/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling;

import static org.junit.Assert.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Common utilities of the tests: input data, expected files (benchmarks) and where the actual output is written. */
public class Base {

    /** Input data of the tests (usage files, execution plan). */
    protected static final String TEST_PATH_INPUT = "src/test/resources/usageprofile/inp/";
    /** Expected files: what the code must keep producing. */
    protected static final String TEST_PATH_BENCHMARK = "src/test/resources/usageprofile/bmk/";
    /** Actual output of the benchmark tests, to compare it with the expected one. */
    protected static final String TEST_PATH_OUTPUT = "target/usageprofile-bmk/";

    /**
     * Writes {@code actual} to the output folder and compares it, ignoring line endings, with the file of the same name in the
     * benchmark folder. Set the system property {@code -Dbmk.update=true} to rewrite the expected files.
     */
    protected static void assertBenchmark(String fileName, String actual) throws IOException {
        Path out = Paths.get(TEST_PATH_OUTPUT + fileName);
        Files.createDirectories(out.getParent());
        Files.write(out, actual.getBytes(StandardCharsets.UTF_8));
        Path expected = Paths.get(TEST_PATH_BENCHMARK + fileName);
        if (Boolean.getBoolean("bmk.update")) {
            Files.createDirectories(expected.getParent());
            Files.write(expected, actual.getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(new String(Files.readAllBytes(expected), StandardCharsets.UTF_8).replace("\r", ""),
                actual.replace("\r", ""));
    }
}
