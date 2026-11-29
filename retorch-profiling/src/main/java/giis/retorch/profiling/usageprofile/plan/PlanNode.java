/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.plan;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A TJob of the execution plan. Immutable; unknown properties of the file are ignored, missing lists are empty. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class PlanNode {
    public final String id;
    public final int stage;
    public final List<String> resources;
    /** Tests executed, as {@code Class#method}. */
    public final List<String> tests;
    /** Ids of the TJobs that must finish before this one. */
    public final List<String> predecessors;

    @JsonCreator
    public PlanNode(@JsonProperty("id") String id, @JsonProperty("stage") int stage,
                    @JsonProperty("resources") List<String> resources, @JsonProperty("tests") List<String> tests,
                    @JsonProperty("predecessors") List<String> predecessors) {
        this.id = id;
        this.stage = stage;
        this.resources = immutable(resources);
        this.tests = immutable(tests);
        this.predecessors = immutable(predecessors);
    }

    private static List<String> immutable(List<String> list) {
        return list == null ? Collections.<String>emptyList() : Collections.unmodifiableList(new ArrayList<>(list));
    }
}
