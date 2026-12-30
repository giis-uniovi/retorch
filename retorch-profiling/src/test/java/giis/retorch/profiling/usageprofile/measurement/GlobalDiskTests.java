/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import giis.retorch.profiling.usageprofile.cost.CostCalculator;
import giis.retorch.profiling.usageprofile.dto.cost.AlternativeDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostItemDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static giis.retorch.profiling.Base.NO_BROWSERS;
import static giis.retorch.profiling.Base.vm;
import static org.junit.Assert.assertEquals;

/**
 * The global disk (peak, KPI, provisioned volume) counts a shared image once, while the footprint of each TJob
 * ({@code Load.diskGb}) keeps its own images.
 */
public class GlobalDiskTests {

    private static final long GIB = 1073741824L;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /** The timeline of TJobs that start at second 1000 (30 s) with containers {@code "<tjob> <image> <image GiB> <volume GiB>"}. */
    private Timeline timeline(String[] tjobs, String... containers) throws IOException {
        StringBuilder csv = new StringBuilder(String.join(";", UsageCsvReader.COLUMNS)).append('\n');
        for (String tjob : tjobs) {
            csv.append(ExecutionMeasurementsTests.phases(tjob, 1000)).append('\n');
        }
        for (int i = 0; i < containers.length; i++) {
            String[] c = containers[i].split(" ");
            csv.append("container;").append(c[0]).append(";;c").append(i).append(";1001;;;;;").append(c[1]).append(';')
                    .append(Long.parseLong(c[2]) * GIB).append(';').append((long) (Double.parseDouble(c[3]) * GIB)).append('\n');
        }
        Path file = tmp.newFile().toPath();
        Files.write(file, csv.toString().getBytes(StandardCharsets.UTF_8));
        return ExecutionMeasurements.read(file).toTimeline();
    }

    private static void assertDisk(double global, double sumOfTheTJobs, Timeline t) {
        assertEquals(global, t.peakDiskGb(), 1e-9);
        assertEquals(sumOfTheTJobs, t.slices.get(15).loads.stream().mapToDouble(l -> l.diskGb).sum(), 1e-9);
    }

    @Test
    public void testASharedImageCountsOnceGloballyAndInEveryTJob() throws IOException {
        String[] two = {"tjoba", "tjobb"};
        assertDisk(2, 4, timeline(two, "tjoba app:1 2 0", "tjobb app:1 2 0"));
        assertDisk(2, 4, timeline(two, "tjoba app:1 2 0", "tjoba app:1 2 0", "tjobb app:1 2 0"));
        assertDisk(3.75, 5.75, timeline(two, "tjoba app:1 2 0.5", "tjobb app:1 2 0.25", "tjobb db:1 1 0")); // the volumes are not shared
        assertDisk(3, 5, timeline(two, "tjoba app:1 2 0", "tjobb app:1 3 0")); // different sizes: the largest one
    }

    @Test
    public void testCostSplitIsConservedWithTheGlobalVolume() throws IOException {
        // three TJobs, each with 2 GiB of its own image plus a shared 4 GiB one: global 4 + 3*2 = 10; per-TJob sum 18
        Timeline t = timeline(new String[]{"tjoba", "tjobb", "tjobc"}, "tjoba shared:1 4 0", "tjoba own-a 2 0",
                "tjobb shared:1 4 0", "tjobb own-b 2 0", "tjobc shared:1 4 0", "tjobc own-c 2 0");
        assertDisk(10, 18, t);
        // 1 USD per GB and second for the volume (30 days * 86400 per GB-month), nothing for the VM
        PriceCatalog catalog = PriceCatalog.builder().addVm(vm("P", "big", 8, 8, 0))
                .addStorage(new PriceCatalog.StorageRate("P", "r1", "ssd", 30.0 * 86400)).build();
        AlternativeDTO alt = new CostCalculator().calculate(t, catalog, NO_BROWSERS).alternatives.get(0);
        double storage = 0;
        double oversubscription = 0;
        for (CostItemDTO i : alt.items) {
            if (i.object == CostObject.STORAGE) {
                storage += i.cost;
                oversubscription += i.phase == Phase.OVERSUBSCRIPTION ? i.cost : 0;
            }
        }
        assertEquals(alt.total, storage, 1e-9);
        assertEquals("the provisioned volume is the global peak", 10.0 * t.slices.size(), storage, 1e-6);
        // the 30 s with containers are charged fully to the TJobs (shares 18/10 > 1 are normalised, no invented idle)
        assertEquals(10.0 * 30, storage - oversubscription, 1e-6);
    }
}
