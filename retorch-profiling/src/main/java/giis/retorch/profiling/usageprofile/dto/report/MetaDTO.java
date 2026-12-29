/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.report;

import giis.retorch.profiling.usageprofile.dto.cost.AlternativeKind;
import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The vocabulary of the page JSON (the values {@code CostItemDTO.phase}, {@code AlternativeDTO.kind} and {@code CostItemDTO.object}
 * can take), so the scripts do not keep their own copy. Immutable.
 */
public final class MetaDTO {
    /** Phases in display order. */
    public final List<Phase> phases = values(Phase.values());
    /** AlternativeDTO kinds. */
    public final List<AlternativeKind> kinds = values(AlternativeKind.values());
    /** Cloud objects that are billed. */
    public final List<CostObject> objects = values(CostObject.values());

    private MetaDTO() {
    }

    private static <T> List<T> values(T[] values) {
        return Collections.unmodifiableList(Arrays.asList(values));
    }

    /** The only vocabulary there is. */
    public static MetaDTO standard() {
        return new MetaDTO();
    }
}
