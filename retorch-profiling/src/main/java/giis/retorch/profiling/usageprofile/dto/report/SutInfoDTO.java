/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.report;

/**
 * Which system under test (SUT) and branch an execution belongs to, shown in the header of the usage profile. Every value
 * is an empty string when unknown (never null). Detected by {@code report.SutDetector}; the field names are the JSON contract.
 */
public final class SutInfoDTO {
    public final String name;
    public final String url;
    public final String branch;

    public SutInfoDTO(String name, String url, String branch) {
        this.name = name == null ? "" : name;
        this.url = url == null ? "" : url;
        this.branch = branch == null ? "" : branch;
    }

    public static SutInfoDTO none() {
        return new SutInfoDTO("", "", "");
    }
}
