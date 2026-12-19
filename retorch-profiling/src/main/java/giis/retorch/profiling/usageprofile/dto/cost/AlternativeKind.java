/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.cost;

/** The kind of a deployment alternative; its name is the value of {@code AlternativeDTO.kind} in the page JSON. */
public enum AlternativeKind {
    VM,
    CONTAINER,
    /** The SUT runs on the cheapest compute alternative and the browsers are rented by the minute. */
    BROWSER_SERVICE
}
