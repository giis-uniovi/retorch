/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.cost;

import giis.retorch.profiling.usageprofile.dto.measurement.Phase;

/** The cost of one (cloud object, TJob, lifecycle phase) combination of an {@link AlternativeDTO}. */
public final class CostItemDTO {
    /** The cloud object that is billed. */
    public final CostObject object;
    /** The TJob charged, or {@code COI} / {@code (idle)} for the cost that belongs to no TJob. */
    public final String tjob;
    /** The lifecycle phase charged, or {@code oversubscription} for the capacity paid but not used. */
    public final Phase phase;
    public final double cost;

    public CostItemDTO(CostObject object, String tjob, Phase phase, double cost) {
        this.object = object;
        this.tjob = tjob;
        this.phase = phase;
        this.cost = cost;
    }
}
