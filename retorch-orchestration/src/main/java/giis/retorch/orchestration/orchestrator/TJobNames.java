/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.orchestrator;

import giis.retorch.orchestration.model.TJob;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** How a TJob and its tests are named in the generated artifacts. */
final class TJobNames {

    private TJobNames() {
    }

    /** The identifier in the pipeline, the env files and the usage file: lower case. */
    static String idOf(TJob tJob) {
        return tJob.getIdTJob().toLowerCase(Locale.ROOT);
    }

    /** The tests as passed to Maven: {@code Class#method}. */
    static List<String> testsOf(TJob tJob) {
        return tJob.getListTestCases().stream()
                .map(test -> test.getTestClass().getSimpleName() + "#" + test.getName())
                .collect(Collectors.toList());
    }
}
