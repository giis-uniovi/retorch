/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.cost;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.cost.AlternativeDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostReportDTO;
import giis.retorch.profiling.usageprofile.measurement.Timeline;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Computes, for every deployment alternative (VMs of the different providers, managed container services and browser
 * services), what the measured execution would cost and how that cost is split between the TJob phases and the cloud
 * objects. It only orchestrates: each kind of alternative is an {@link IAlternativeCost} strategy ({@link VmCost},
 * {@link ContainerCost}, {@link BrowserServiceCost}) and the result is sorted by total, cheapest first.
 * <p>
 * Cost model. Every second of the execution is a cost slice:
 * <ul>
 *   <li>VM: the slice costs {@code hourly/3600}. During a COI phase it is charged to that phase. Otherwise it is split
 *   between the running TJob phases in proportion to the share of the VM they use (the dominant of CPU and memory),
 *   and the unused remainder is the <b>oversubscription</b>.</li>
 *   <li>Volume: same rule, over the provisioned GB (the disk peak) and the prorated GB-month price.</li>
 *   <li>Container service: pay-per-use, each TJob phase is charged the vCPU and GB it actually used, so there is no
 *   oversubscription (the COI phases run outside the service and are not charged).</li>
 *   <li>Browser service (e.g. AWS Device Farm): the SUT keeps running on the cheapest of the alternatives above and
 *   every TJob that uses a browser rents one browser session during its test execution phase, billed per minute.</li>
 * </ul>
 */
public class CostCalculator {

    private static final Comparator<AlternativeDTO> BY_TOTAL = Comparator.comparingDouble((AlternativeDTO a) -> a.total);
    /** The strategies in the order they run: the browser services build on the cheapest of the alternatives before them. */
    private final List<IAlternativeCost> strategies;

    public CostCalculator() {
        this(Arrays.asList(new VmCost(), new ContainerCost(), new BrowserServiceCost()));
    }

    CostCalculator(List<IAlternativeCost> strategies) {
        this.strategies = new ArrayList<>(strategies);
    }

    /**
     * @param browserTjobs the (case-insensitive) ids of the TJobs that use a browser, which the browser services of the
     *                     catalog are charged for (empty if there are none)
     */
    public CostReportDTO calculate(Timeline timeline, PriceCatalog catalog, Set<String> browserTjobs) {
        CostContext context = new CostContext(timeline, catalog, lowerCase(browserTjobs));
        List<AlternativeDTO> alternatives = new ArrayList<>();
        for (IAlternativeCost strategy : strategies) {
            List<AlternativeDTO> previous = Collections.unmodifiableList(new ArrayList<>(alternatives));
            alternatives.addAll(strategy.calculate(context, previous));
        }
        alternatives.sort(BY_TOTAL);
        return new CostReportDTO(context.peakCpu, context.peakMemGb, context.peakDiskGb, timeline.slices.size(),
                alternatives, context.warnings);
    }

    private static Set<String> lowerCase(Set<String> ids) {
        Set<String> result = new HashSet<>();
        for (String id : ids) {
            result.add(ProfilingUtil.lower(id));
        }
        return result;
    }
}
