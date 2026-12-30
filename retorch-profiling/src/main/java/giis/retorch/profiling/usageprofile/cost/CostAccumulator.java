/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.cost;

import giis.retorch.profiling.usageprofile.dto.cost.CostItemDTO;
import giis.retorch.profiling.usageprofile.dto.cost.CostObject;
import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Aggregates costs by (object, tjob, phase), keeping the order in which each combination first appeared. */
final class CostAccumulator {
    private static final class Entry {
        final CostObject object;
        final String tjob;
        final Phase phase;
        double cost;

        Entry(CostObject object, String tjob, Phase phase) {
            this.object = object;
            this.tjob = tjob;
            this.phase = phase;
        }
    }

    private final Map<CostObject, Map<String, Map<Phase, Entry>>> index = new EnumMap<>(CostObject.class);
    private final List<Entry> ordered = new ArrayList<>();

    void add(CostObject object, String tjob, Phase phase, double cost) {
        Map<Phase, Entry> phases = index.computeIfAbsent(object, ignored -> new HashMap<>())
                .computeIfAbsent(tjob, ignored -> new EnumMap<>(Phase.class));
        Entry entry = phases.get(phase);
        if (entry == null) {
            entry = new Entry(object, tjob, phase);
            phases.put(phase, entry);
            ordered.add(entry);
            entry.cost = cost;
        } else {
            entry.cost += cost;
        }
    }

    List<CostItemDTO> items() {
        List<CostItemDTO> result = new ArrayList<>(ordered.size());
        for (Entry entry : ordered) {
            result.add(new CostItemDTO(entry.object, entry.tjob, entry.phase, entry.cost));
        }
        return result;
    }
}
