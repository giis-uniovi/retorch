/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.cost;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.cost.AlternativeDTO;
import giis.retorch.profiling.usageprofile.dto.cost.AlternativeKind;
import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import giis.retorch.profiling.usageprofile.measurement.Load;
import giis.retorch.profiling.usageprofile.measurement.Slice;
import giis.retorch.profiling.usageprofile.measurement.Timeline;
import giis.retorch.profiling.usageprofile.pricing.PriceCatalog;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Virtual machines: per provider and region, the cheapest 3 VMs of distinct shape that fit the peak CPU and memory. Per
 * second the VM costs {@code hourly/3600}. During a COI phase it is charged to that phase; otherwise it is split between the
 * running TJob phases in proportion to the share of the VM they use (the dominant of CPU and memory) and the unused
 * remainder is the oversubscription. The volume is provisioned at {@code max(1, ceil(peak disk GB))} and split the same
 * way with its prorated GB-month price.
 */
final class VmCost implements IAlternativeCost {

    static final String COI = "COI";
    static final String IDLE = "(idle)";
    private static final double SECONDS_PER_MONTH = 30.0 * 86400;

    @Override
    public List<AlternativeDTO> calculate(CostContext context, List<AlternativeDTO> existing) {
        List<AlternativeDTO> result = new ArrayList<>();
        double provisionedGb = Math.max(1, Math.ceil(context.peakDiskGb));
        for (VmSelection selection : VmSelection.byProviderRegion(context.catalog)) {
            List<PriceCatalog.VmOffer> offers = selection.cheapestFittingShapes(context.peakCpu, context.peakMemGb);
            if (offers.isEmpty()) {
                context.warnings.add("No " + selection.provider + " VM in " + selection.region
                        + " is large enough for the peak usage (" + ProfilingUtil.fmt(context.peakCpu) + " vCPU, "
                        + ProfilingUtil.fmt(context.peakMemGb) + " GB)");
            }
            PriceCatalog.StorageRate disk = selection.cheapestStorage(context.catalog);
            for (PriceCatalog.VmOffer vm : offers) {
                result.add(alternative(context.timeline, vm, disk, provisionedGb));
            }
        }
        return result;
    }

    private static AlternativeDTO alternative(Timeline timeline, PriceCatalog.VmOffer vm, PriceCatalog.StorageRate disk,
                                           double provisionedGb) {
        CostAccumulator acc = new CostAccumulator();
        double vmSecond = vm.hourly / 3600.0;
        double diskSecond = disk == null ? 0 : disk.gbMonth * provisionedGb / SECONDS_PER_MONTH;
        for (Slice s : timeline.slices) {
            if (s.coiPhase != null) {
                acc.add(CostObject.COMPUTE, COI, s.coiPhase, vmSecond);
                acc.add(CostObject.STORAGE, COI, s.coiPhase, diskSecond);
            } else {
                split(acc, CostObject.COMPUTE, s, vmSecond, l -> Math.max(l.cpu / vm.vcpu, l.memGb / vm.memGb));
                split(acc, CostObject.STORAGE, s, diskSecond, l -> l.diskGb / provisionedGb);
            }
        }
        return new AlternativeDTO(vm.provider + "/" + vm.region + "/" + vm.name, vm.provider, AlternativeKind.VM,
                vm.name + " (" + ProfilingUtil.fmt(vm.vcpu) + " vCPU, " + ProfilingUtil.fmt(vm.memGb) + " GB)", vm.region,
                vm.hourly, acc.items()).withReservations(vm.reservations);
    }

    /** Splits {@code cost} between the loads by their share of the capacity; what is not used is oversubscription. */
    private static void split(CostAccumulator acc, CostObject object, Slice slice, double cost,
                              ToDoubleFunction<Load> share) {
        double total = 0;
        for (Load l : slice.loads) {
            total += share.applyAsDouble(l);
        }
        double divisor = Math.max(1.0, total);
        for (Load l : slice.loads) {
            acc.add(object, l.tjob, l.phase, cost * share.applyAsDouble(l) / divisor);
        }
        acc.add(object, IDLE, Phase.OVERSUBSCRIPTION, cost * Math.max(0.0, 1.0 - total));
    }
}
