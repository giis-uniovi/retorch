/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.plan;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Reads the execution plan written by the orchestrator ({@code .retorch/executionplan.json}):
 * {@code {"tjobs":[{"id","stage","resources","tests","predecessors"}]}}. The profiling module does not depend on the
 * orchestration module, so it has its own small classes for that file.
 */
public final class ExecutionPlanReader {

    /** The properties of every TJob of the file, the contract with the orchestration module (extra ones are ignored). */
    public static final List<String> NODE_FIELDS = Collections.unmodifiableList(
            Arrays.asList("id", "stage", "resources", "tests", "predecessors"));
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ExecutionPlanReader() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private static class PlanFile {
        public List<PlanNode> tjobs = new ArrayList<>();
    }

    /**
     * The plan of the file: {@link ExecutionPlan#none()} if {@code planJson} is null or the file does not exist, else its
     * TJobs in file order (possibly none).
     */
    public static ExecutionPlan read(Path planJson) throws IOException {
        if (planJson == null || !Files.exists(planJson)) {
            return ExecutionPlan.none();
        }
        PlanFile file = MAPPER.readValue(planJson.toFile(), PlanFile.class);
        return ExecutionPlan.of(file.tjobs == null ? new ArrayList<PlanNode>() : file.tjobs);
    }
}
