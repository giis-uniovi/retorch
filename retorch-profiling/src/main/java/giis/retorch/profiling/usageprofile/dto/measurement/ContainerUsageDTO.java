/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.dto.measurement;

/**
 * Resources used by one container (deployed resource) of a TJob. CPU in cores, memory and storage in GB (1024^3).
 * Immutable; the field names are the JSON contract.
 */
public final class ContainerUsageDTO {
    public final String name;
    /** Image name, empty when unknown. */
    public final String image;
    public final double peakCpu;
    public final double avgCpu;
    public final double peakMemGb;
    public final double avgMemGb;
    /** Peak size of the writable layer of the container. */
    public final double layerGb;
    public final double imageGb;
    public final double volumeGb;
    /** {@code layerGb + imageGb + volumeGb}. */
    public final double storageGb;

    public ContainerUsageDTO(String name, String image, double peakCpu, double avgCpu, double peakMemGb, double avgMemGb, // NOSONAR: one value per field of the JSON contract
                             double layerGb, double imageGb, double volumeGb) {
        this.name = name;
        this.image = image;
        this.peakCpu = peakCpu;
        this.avgCpu = avgCpu;
        this.peakMemGb = peakMemGb;
        this.avgMemGb = avgMemGb;
        this.layerGb = layerGb;
        this.imageGb = imageGb;
        this.volumeGb = volumeGb;
        this.storageGb = layerGb + imageGb + volumeGb;
    }
}
