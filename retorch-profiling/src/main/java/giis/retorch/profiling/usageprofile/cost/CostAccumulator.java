/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.cost;

import giis.retorch.profiling.usageprofile.dto.cost.CostItemDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Aggregates costs by (object, tjob, phase), keeping the order in which each combination first appeared. */
final class CostAccumulator {
    private final Map<ItemKey, CostItemDTO> items = new LinkedHashMap<>();

    void add(CostObject object, String tjob, Phase phase, double cost) {
        ItemKey key = new ItemKey(object, tjob, phase);
        CostItemDTO previous = items.get(key);
        items.put(key, new CostItemDTO(object, tjob, phase, (previous == null ? 0 : previous.cost) + cost));
    }

    List<CostItemDTO> items() {
        return new ArrayList<>(items.values());
    }

    /** The combination a cost is aggregated by. */
    private static final class ItemKey {
        private final CostObject object;
        private final String tjob;
        private final Phase phase;

        ItemKey(CostObject object, String tjob, Phase phase) {
            this.object = object;
            this.tjob = tjob;
            this.phase = phase;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof ItemKey)) {
                return false;
            }
            ItemKey o = (ItemKey) other;
            return object == o.object && phase == o.phase && tjob.equals(o.tjob);
        }

        @Override
        public int hashCode() {
            return Objects.hash(object, tjob, phase);
        }
    }
}
