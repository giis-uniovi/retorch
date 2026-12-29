/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.cost;

import giis.retorch.profiling.usageprofile.dto.cost.CostItemDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Aggregates costs by (object, tjob, phase), keeping the order in which each combination first appeared. */
final class CostAccumulator {
    private final Map<List<Object>, CostItemDTO> items = new LinkedHashMap<>();

    void add(CostObject object, String tjob, Phase phase, double cost) {
        items.merge(Arrays.asList(object, tjob, phase), new CostItemDTO(object, tjob, phase, cost),
                (sum, item) -> new CostItemDTO(object, tjob, phase, sum.cost + item.cost));
    }

    List<CostItemDTO> items() {
        return new ArrayList<>(items.values());
    }
}
