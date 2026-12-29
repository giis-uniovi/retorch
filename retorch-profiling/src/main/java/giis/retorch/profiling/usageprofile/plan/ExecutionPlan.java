/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.plan;

import giis.retorch.profiling.shared.ProfilingException;
import giis.retorch.profiling.shared.ProfilingUtil;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * The TJobs of the execution plan, in file order. A plan that was not given (or whose file does not exist) is
 * {@link #none()}: it is not {@link #isPresent() present}, so there is no execution graph. A plan read from a file
 * with no TJobs is present and empty. Immutable.
 */
public final class ExecutionPlan {

    private static final ExecutionPlan NONE = new ExecutionPlan(Collections.<PlanNode>emptyList(), false);

    private final List<PlanNode> nodes;
    private final boolean present;

    private ExecutionPlan(List<PlanNode> nodes, boolean present) {
        this.nodes = ProfilingUtil.immutableCopy(nodes);
        this.present = present;
    }

    /** The plan of a file that exists (possibly without TJobs). */
    public static ExecutionPlan of(List<PlanNode> nodes) {
        return new ExecutionPlan(nodes, true);
    }

    /** No plan at all: no execution graph. */
    public static ExecutionPlan none() {
        return NONE;
    }

    public List<PlanNode> nodes() {
        return nodes;
    }

    /** False when no plan file was given or it does not exist. */
    public boolean isPresent() {
        return present;
    }

    /** Ids of the TJobs that use a browser: those with a resource whose name matches {@code pattern} (case-insensitive regex, anywhere in the name). */
    public Set<String> browserTjobs(String pattern) {
        Pattern wanted;
        try {
            wanted = Pattern.compile(pattern, Pattern.CASE_INSENSITIVE);
        } catch (PatternSyntaxException e) {
            throw new ProfilingException("The browser resource pattern is not a valid regular expression: " + pattern, e);
        }
        Set<String> ids = new HashSet<>();
        for (PlanNode node : nodes) {
            for (String resource : node.resources) {
                if (wanted.matcher(resource).find()) {
                    ids.add(node.id);
                }
            }
        }
        return ids;
    }
}
