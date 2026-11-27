/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.report;

import giis.retorch.profiling.usageprofile.dto.cost.AlternativeKind;
import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The vocabulary of the page JSON (the values {@code CostItemDTO.phase}, {@code AlternativeDTO.kind} and {@code CostItemDTO.object}
 * can take), so the scripts do not keep their own copy. Immutable.
 */
public final class MetaDTO {
    /** Phase labels in display order. */
    public final List<String> phases;
    /** AlternativeDTO kinds. */
    public final List<String> kinds;
    /** Cloud objects that are billed. */
    public final List<String> objects;

    private MetaDTO() {
        this.phases = Phase.labels();
        List<String> kindNames = new ArrayList<>();
        for (AlternativeKind k : AlternativeKind.values()) {
            kindNames.add(k.name());
        }
        List<String> objectLabels = new ArrayList<>();
        for (CostObject o : CostObject.values()) {
            objectLabels.add(o.label());
        }
        this.kinds = Collections.unmodifiableList(kindNames);
        this.objects = Collections.unmodifiableList(objectLabels);
    }

    /** The only vocabulary there is. */
    public static MetaDTO standard() {
        return new MetaDTO();
    }
}
