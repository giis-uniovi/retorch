/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;


import giis.retorch.profiling.usageprofile.dto.measurement.Phase;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What {@link UsageCsvReader} reads from the usage file: phase windows, container rows and samples. */
final class UsageData {

    /** The phases of one TJob: the instants where its set-up, test execution and teardown start, and where it ends. */
    static final class Window {
        final String tjob;
        final double setupStart;
        final double execStart;
        final double teardownStart;
        final double teardownEnd;

        Window(String tjob, double setupStart, double execStart, double teardownStart, double teardownEnd) {
            this.tjob = tjob;
            this.setupStart = setupStart;
            this.execStart = execStart;
            this.teardownStart = teardownStart;
            this.teardownEnd = teardownEnd;
        }

        /** The phase the TJob is in at second {@code t}, or null if it is not running. */
        Phase phaseAt(double t) {
            if (t < setupStart || t > teardownEnd) {
                return null;
            }
            if (t < execStart) {
                return Phase.TJOB_SETUP;
            }
            return t < teardownStart ? Phase.TJOB_TESTEXEC : Phase.TJOB_TEARDOWN;
        }
    }

    /** The COI lifecycle: set-up of the infrastructure at the start of the execution and tear-down at the end. */
    static final class CoiWindow {
        final double setupStart;
        final double setupEnd;
        final double teardownStart;
        final double teardownEnd;

        CoiWindow(double setupStart, double setupEnd, double teardownStart, double teardownEnd) {
            this.setupStart = setupStart;
            this.setupEnd = setupEnd;
            this.teardownStart = teardownStart;
            this.teardownEnd = teardownEnd;
        }

        /** The COI phase at second {@code t}, or null if no COI phase is running. */
        Phase phaseAt(double t) {
            if (t >= setupStart && t < setupEnd) {
                return Phase.COI_SETUP;
            }
            return t >= teardownStart && t <= teardownEnd ? Phase.COI_TEARDOWN : null;
        }
    }

    /** CPU (cores), memory and writable layer (GB) of one container at one second. */
    static final class Sample {
        final double sec;
        final double cpu;
        final double memGb;
        final double diskGb;

        Sample(double sec, double cpu, double memGb, double diskGb) {
            this.sec = sec;
            this.cpu = cpu;
            this.memGb = memGb;
            this.diskGb = diskGb;
        }
    }

    /** What a {@code container} row says about a container: first-seen time, image and sizes (bytes converted to GB). */
    static final class ContainerInfo {
        final double firstSeen;
        final String image;
        final double imageGb;
        final double volumeGb;

        ContainerInfo(double firstSeen, String image, double imageGb, double volumeGb) {
            this.firstSeen = firstSeen;
            this.image = image;
            this.imageGb = imageGb;
            this.volumeGb = volumeGb;
        }
    }

    final List<Window> windows = new ArrayList<>();
    // tjob -> container -> its container row (only in files that have container rows)
    final Map<String, Map<String, ContainerInfo>> containerInfo = new HashMap<>();
    // tjob -> container -> chronologically ordered samples
    final Map<String, Map<String, List<Sample>>> samples = new HashMap<>();
    /** The COI lifecycle, or null when the file has no COI phases. */
    CoiWindow coi;
}
