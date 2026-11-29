/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import giis.retorch.profiling.usageprofile.cost.CostCalculator;
import giis.retorch.profiling.usageprofile.dto.cost.AlternativeDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostItemDTO;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static giis.retorch.profiling.usageprofile.TestFixtures.NO_BROWSERS;
import static giis.retorch.profiling.usageprofile.TestFixtures.DATA;
import static giis.retorch.profiling.usageprofile.TestFixtures.vm;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The global disk (peak, KPI, provisioned volume) counts a shared image once, while the footprint of each TJob
 * ({@code Load.diskGb}) keeps its own images.
 */
public class GlobalDiskTests {

    private static final long GIB = 1073741824L;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** Phases of a TJob: set-up, test execution and tear-down of 10 s each, from {@code start}. */
    private static String phases(String tjob, long start) {
        return "phase;" + tjob + ";0;tjob-setup;" + start + ";" + (start + 10) + ";;;;;;\n"
                + "phase;" + tjob + ";0;tjob-testexec;" + (start + 10) + ";" + (start + 20) + ";;;;;;\n"
                + "phase;" + tjob + ";0;tjob-teardown;" + (start + 20) + ";" + (start + 30) + ";;;;;;\n";
    }

    /** A container (first seen 1 s after the start, with one sample of zero layer) of {@code image}. */
    private static String container(String tjob, long start, String name, String image, long imageBytes, long volume) {
        return "container;" + tjob + ";;" + name + ";" + (start + 1) + ";;;;;" + image + ";" + imageBytes + ";" + volume + "\n"
                + "sample;" + tjob + ";;" + name + ";" + (start + 1) + ";;10;" + GIB + ";0;;;\n";
    }

    private Timeline timeline(String body) throws IOException {
        Path file = tmp.newFile().toPath();
        Files.write(file, ("kind;tjobname;stage;item;start;end;cpu_percent;mem_bytes;disk_bytes;image;image_bytes;volume_bytes\n"
                + body).getBytes(StandardCharsets.UTF_8));
        return ExecutionMeasurements.read(file).toTimeline();
    }

    /** The highest sum of the per-TJob footprints (what the global peak used to be). */
    private static double perTJobSum(Timeline t) {
        double max = 0;
        for (Slice s : t.slices) {
            double sum = 0;
            for (Load l : s.loads) {
                sum += l.diskGb;
            }
            max = Math.max(max, sum);
        }
        return max;
    }

    @Test
    public void testImageSharedByParallelTJobsCountsOnceGloballyAndTwicePerTJob() throws IOException {
        Timeline t = timeline(phases("tjoba", 1000) + phases("tjobb", 1000)
                + container("tjoba", 1000, "x-a", "app:1", 2 * GIB, 0)
                + container("tjobb", 1000, "x-b", "app:1", 2 * GIB, 0));
        assertEquals(2.0, t.peakDiskGb(), 1e-9);
        assertEquals(4.0, perTJobSum(t), 1e-9);
        for (Load l : t.slices.get(15).loads) {
            assertEquals(2.0, l.diskGb, 1e-9); // each TJob still owns its full image
        }
        assertEquals(2.0, t.slices.get(15).globalDiskGb, 1e-9);
    }

    @Test
    public void testVolumesAddUpAndOnlyTheImageIsShared() throws IOException {
        Timeline t = timeline(phases("tjoba", 1000) + phases("tjobb", 1000)
                + container("tjoba", 1000, "x-a", "app:1", 2 * GIB, GIB / 2)
                + container("tjobb", 1000, "x-b", "app:1", 2 * GIB, GIB / 4)
                + container("tjobb", 1000, "y-b", "db:1", GIB, 0));
        assertEquals(2.0 + 0.5 + 0.25 + 1.0, t.peakDiskGb(), 1e-9);
    }

    @Test
    public void testSameImageWithDifferentSizesUsesTheLargest() throws IOException {
        Timeline t = timeline(phases("tjoba", 1000) + phases("tjobb", 1000)
                + container("tjoba", 1000, "x-a", "app:1", 2 * GIB, 0)
                + container("tjobb", 1000, "x-b", "app:1", 3 * GIB, 0));
        assertEquals(3.0, t.peakDiskGb(), 1e-9);
        assertEquals(5.0, perTJobSum(t), 1e-9);
    }

    @Test
    public void testTJobsThatDoNotOverlapHaveNoSharingEffect() throws IOException {
        Timeline t = timeline(phases("tjoba", 1000) + phases("tjobb", 2000)
                + container("tjoba", 1000, "x-a", "app:1", 2 * GIB, 0)
                + container("tjobb", 2000, "x-b", "app:1", 2 * GIB, 0));
        assertEquals(2.0, t.peakDiskGb(), 1e-9);
        assertEquals(t.peakDiskGb(), perTJobSum(t), 1e-9);
    }

    @Test
    public void testImageSharedWithABrowserContainerCountsOnce() throws IOException {
        // chrome-1 is one container of both TJobs: each row holds the full 1 GiB image; tjoba also has its own node
        Timeline t = timeline(phases("tjoba", 1000) + phases("tjobb", 1000)
                + container("tjoba", 1000, "node-a", "sel/chrome:4", GIB, 0)
                + container("tjoba", 1000, "chrome-1", "sel/chrome:4", GIB, 0)
                + container("tjobb", 1000, "chrome-1", "sel/chrome:4", GIB, 0));
        assertEquals(1.0, t.peakDiskGb(), 1e-9);
        // only the shared browser: each TJob keeps the whole image (its own footprint), the global disk counts it once
        Timeline browser = timeline(phases("tjoba", 1000) + phases("tjobb", 1000)
                + container("tjoba", 1000, "chrome-1", "sel/chrome:4", GIB, 0)
                + container("tjobb", 1000, "chrome-1", "sel/chrome:4", GIB, 0));
        assertEquals(1.0, browser.peakDiskGb(), 1e-9);
        assertEquals(2.0, perTJobSum(browser), 1e-9);
    }

    @Test
    public void testCostSplitIsConservedWithTheGlobalVolume() throws IOException {
        // three TJobs, each with 2 GiB of its own image plus a shared 4 GiB one: global 4 + 3*2 = 10; per-TJob sum 18
        Timeline t = timeline(phases("tjoba", 1000) + phases("tjobb", 1000) + phases("tjobc", 1000)
                + container("tjoba", 1000, "s-a", "shared:1", 4 * GIB, 0) + container("tjoba", 1000, "o-a", "own-a", 2 * GIB, 0)
                + container("tjobb", 1000, "s-b", "shared:1", 4 * GIB, 0) + container("tjobb", 1000, "o-b", "own-b", 2 * GIB, 0)
                + container("tjobc", 1000, "s-c", "shared:1", 4 * GIB, 0) + container("tjobc", 1000, "o-c", "own-c", 2 * GIB, 0));
        assertEquals(10.0, t.peakDiskGb(), 1e-9);
        assertEquals(18.0, perTJobSum(t), 1e-9);
        // 1 USD per GB and second for the volume (30 days * 86400 per GB-month), nothing for the VM
        PriceCatalog catalog = PriceCatalog.builder().addVm(vm("P", "big", 8, 8, 0))
                .addStorage(new PriceCatalog.StorageRate("P", "r1", "ssd", 30.0 * 86400)).build();
        AlternativeDTO alt = new CostCalculator().calculate(t, catalog, NO_BROWSERS).alternatives.get(0);
        double all = 0;
        double storage = 0;
        double oversubscription = 0;
        for (CostItemDTO i : alt.items) {
            all += i.cost;
            if (i.object == CostObject.STORAGE) {
                storage += i.cost;
                if (i.phase == Phase.OVERSUBSCRIPTION) {
                    oversubscription += i.cost;
                }
            }
        }
        assertEquals(alt.total, all, 1e-9);
        assertEquals(10.0 * t.slices.size(), storage, 1e-6); // the provisioned volume is the global peak
        // the 30 s with the TJobs running are charged fully to them (shares 18/10 > 1 are normalised, no invented idle)
        assertEquals(10.0 * 30, storage - oversubscription, 1e-6);
    }

    @Test
    public void testTrimmedEshopFixtureSharesTheCommonImages() throws IOException {
        Timeline t = ExecutionMeasurements.read(Paths.get(DATA + "usage-eshop-trimmed.csv")).toTimeline();
        double rabbit = 176471237 / (double) GIB;
        double mssql = 1469573634 / (double) GIB;
        double web = 150553010 / (double) GIB;
        double layers = (57344 + 115712) / (double) GIB;
        double volume = 71560 / (double) GIB;
        double perTJob = rabbit + mssql + web + layers + volume;
        assertEquals(3 * perTJob, perTJobSum(t), 1e-9);
        assertEquals(rabbit + mssql + 3 * (web + layers + volume), t.peakDiskGb(), 1e-9);
        assertTrue(t.peakDiskGb() < perTJobSum(t) * 0.6);
    }
}
