/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import giis.retorch.profiling.usageprofile.dto.cost.AlternativeDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostItemDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import giis.retorch.profiling.usageprofile.dto.plan.ExecutionGraphDTO;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import giis.retorch.profiling.usageprofile.measurement.ExecutionMeasurements;
import giis.retorch.profiling.usageprofile.measurement.Timeline;
import giis.retorch.profiling.usageprofile.plan.ExecutionGraphBuilder;
import giis.retorch.profiling.usageprofile.plan.ExecutionPlan;
import giis.retorch.profiling.usageprofile.plan.ExecutionPlanReader;
import giis.retorch.profiling.usageprofile.pricing.IHttpClient;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import giis.retorch.profiling.usageprofile.pricing.ProviderRegions;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.LoggerFactory;

/** Common utilities of the tests: input data, expected files (benchmarks) and where the actual output is written. */
public class Base {

    public static final ObjectMapper MAPPER = new ObjectMapper();


    /** Input data of the tests (usage files, execution plan). */
    public static final String TEST_PATH_INPUT = "src/test/resources/usageprofile/inp/";
    /** Expected files: what the code must keep producing. */
    public static final String TEST_PATH_BENCHMARK = "src/test/resources/usageprofile/bmk/";
    /** Actual output of the benchmark tests, to compare it with the expected one. */
    public static final String TEST_PATH_OUTPUT = "target/usageprofile-bmk/";

    /**
     * Writes {@code actual} to the output folder and compares it, ignoring line endings, with the file of the same name in the
     * benchmark folder. Set the system property {@code -Dbmk.update=true} to rewrite the expected files.
     */
    public static void assertBenchmark(String fileName, String actual) throws IOException {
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

    /** The classic two settings: Azure and AWS regions (comma separated, blank = disabled). */
    public static ProviderRegions azureAws(String azure, String aws) {
        return ProviderRegions.none().with("azure", azure).with("aws", aws);
    }

    /** No TJob uses a browser. */
    public static final Set<String> NO_BROWSERS = java.util.Collections.emptySet();

    /** A file of the fixtures shared with the orchestration module ({@code src/test/resources/contract}). */
    public static Path fixture(String name) throws URISyntaxException {
        return Paths.get(Base.class.getClassLoader().getResource("contract/" + name).toURI());
    }

    /** A price provider cannot reach anything. */
    public static final IHttpClient NO_HTTP = url -> {
        throw new IOException("no network in tests");
    };

    /** The messages that {@code source} logs while {@code action} runs. */
    public static List<String> logged(Class<?> source, Runnable action) {
        Logger logger = (Logger) LoggerFactory.getLogger(source);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            action.run();
        } finally {
            logger.detachAppender(appender);
        }
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage).collect(Collectors.toList());
    }

    /** The canned body of an HTTP response. */
    public static InputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    /** The measurements of {@code usage.csv} (two TJobs, 81 seconds). */
    public static ExecutionMeasurements measurements() throws IOException {
        return ExecutionMeasurements.read(Paths.get(TEST_PATH_INPUT + "usage.csv"));
    }

    /** The timeline of {@code usage.csv}. */
    public static Timeline timeline() throws IOException {
        return measurements().toTimeline();
    }

    /** The execution plan of {@code executionplan.json}. */
    public static ExecutionPlan executionPlan() throws IOException {
        return ExecutionPlanReader.read(Paths.get(TEST_PATH_INPUT + "executionplan.json"));
    }

    /** The execution graph of a plan with these measurements, containers included. */
    public static ExecutionGraphDTO graph(ExecutionPlan plan, ExecutionMeasurements measurements) {
        return ExecutionGraphBuilder.build(plan, measurements.tjobMetrics(measurements.toTimeline()),
                measurements.containerUsage());
    }

    /** The raw text of {@code <script type="application/json" id="...">} of a page. */
    public static String scriptBlock(String html, String id) {
        String open = "<script type=\"application/json\" id=\"" + id + "\">";
        int start = html.indexOf(open);
        assertTrue("the page has the " + id + " block", start >= 0);
        int content = start + open.length();
        int end = html.indexOf("</script>", content);
        assertTrue("the " + id + " block is closed", end >= content);
        return html.substring(content, end);
    }

    /** {@code usage-containers.csv}: the 12-column file with {@code container} rows. */
    public static ExecutionMeasurements containers() throws IOException {
        return ExecutionMeasurements.read(Paths.get(TEST_PATH_INPUT + "usage-containers.csv"));
    }

    public static PriceCatalog.VmOffer vm(String provider, String name, double vcpu, double mem, double hourly) {
        return new PriceCatalog.VmOffer(provider, "r1", name, vcpu, mem, hourly);
    }

    public static PriceCatalog smallCatalog() {
        return smallCatalogBuilder().build();
    }

    public static PriceCatalog.Builder smallCatalogBuilder() {
        return smallCatalogBuilder(vm("P", "big", 4, 8, 3.6));
    }

    /** Like {@link #smallCatalogBuilder()} with this VM. */
    public static PriceCatalog.Builder smallCatalogBuilder(PriceCatalog.VmOffer vm) {
        return PriceCatalog.builder().fetchedAt(1700000000000L)
                .addVm(vm)
                .addContainer(new PriceCatalog.ContainerRate("P", "r1", "Serverless", 1, 1))
                .addStorage(new PriceCatalog.StorageRate("P", "r1", "ssd", 0.1));
    }

    public static boolean hasItem(AlternativeDTO alt, CostObject object, String tjob, Phase phase) {
        for (CostItemDTO i : alt.items) {
            if (object == i.object && tjob.equals(i.tjob) && phase == i.phase) return true;
        }
        return false;
    }

    public static List<String> texts(JsonNode array) {
        List<String> out = new ArrayList<>();
        for (JsonNode n : array) {
            out.add(n.asText());
        }
        return out;
    }

    public static Set<String> names(JsonNode node) {
        Set<String> result = new HashSet<>();
        Iterator<String> it = node.fieldNames();
        while (it.hasNext()) result.add(it.next());
        return result;
    }

    public static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    /** The report data, independent of the order of its fields or the contents of other script blocks. */
    public static JsonNode embeddedJson(String html) throws IOException {
        return MAPPER.readTree(scriptBlock(html, "data"));
    }

    public static String html(Path out) throws IOException {
        return new String(Files.readAllBytes(out), StandardCharsets.UTF_8);
    }
}
