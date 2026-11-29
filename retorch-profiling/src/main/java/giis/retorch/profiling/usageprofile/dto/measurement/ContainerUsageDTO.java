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

    /** The highest and the mean value of a resource of a container (not part of the JSON: it only groups constructor arguments). */
    public static final class Stats {
        private final double peak;
        private final double average;

        public Stats(double peak, double average) {
            this.peak = peak;
            this.average = average;
        }
    }

    /**
     * @param cpu   peak and average CPU (cores)
     * @param memGb peak and average memory (GB)
     */
    public ContainerUsageDTO(String name, String image, Stats cpu, Stats memGb, double layerGb, double imageGb,
                             double volumeGb) {
        this.name = name;
        this.image = image;
        this.peakCpu = cpu.peak;
        this.avgCpu = cpu.average;
        this.peakMemGb = memGb.peak;
        this.avgMemGb = memGb.average;
        this.layerGb = layerGb;
        this.imageGb = imageGb;
        this.volumeGb = volumeGb;
        this.storageGb = layerGb + imageGb + volumeGb;
    }
}
