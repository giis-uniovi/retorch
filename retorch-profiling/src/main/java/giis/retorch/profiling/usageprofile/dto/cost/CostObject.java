/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.cost;

import com.fasterxml.jackson.annotation.JsonValue;

/** The cloud object that is billed; its label is the value of {@code CostItemDTO.object} in the page JSON. */
public enum CostObject {
    COMPUTE("compute"),
    STORAGE("storage"),
    /** A browser or device rented by the minute. */
    BROWSER("browser");

    private final String label;

    CostObject(String label) {
        this.label = label;
    }

    /** The string used in the JSON. */
    @JsonValue
    public String label() {
        return label;
    }
}
