/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.measurement;

import com.fasterxml.jackson.annotation.JsonValue;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The lifecycle phases a cost or a load can belong to, in display order. The label is the exact string written in the
 * usage file and in the JSON of the page ({@code CostItemDTO.phase}). {@link #OVERSUBSCRIPTION} is not a lifecycle phase
 * but the capacity paid and not used, shown as one more phase.
 */
public enum Phase {
    COI_SETUP("COI-setup"),
    TJOB_SETUP("tjob-setup"),
    TJOB_TESTEXEC("tjob-testexec"),
    TJOB_TEARDOWN("tjob-teardown"),
    COI_TEARDOWN("coi-teardown"),
    OVERSUBSCRIPTION("oversubscription");

    private final String label;

    Phase(String label) {
        this.label = label;
    }

    /** The string used in the usage file and in the JSON. */
    @JsonValue
    public String label() {
        return label;
    }

    /** The labels of all the phases in display order. */
    public static List<String> labels() {
        List<String> labels = new ArrayList<>();
        for (Phase p : values()) {
            labels.add(p.label);
        }
        return Collections.unmodifiableList(labels);
    }
}
