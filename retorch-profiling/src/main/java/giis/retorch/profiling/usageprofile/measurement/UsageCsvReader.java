/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.measurement;

import giis.retorch.profiling.usageprofile.measurement.UsageData.ContainerInfo;
import giis.retorch.profiling.usageprofile.measurement.UsageData.Sample;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses and validates the single usage file exported by the pipeline. Columns:
 * {@code kind;tjobname;stage;item;start;end;cpu_percent;mem_bytes;disk_bytes[;image;image_bytes;volume_bytes]}
 * (the last three are optional, older files do not have them). A {@code phase} row gives the
 * start and end of a lifecycle phase ({@code item}) of a TJob (the COI phases belong to the TJob named
 * {@code COI}); a {@code sample} row gives the CPU, memory and disk of a container ({@code item}) at {@code start}.
 * A {@code container} row (optional) gives, at its {@code start} (the first time the container was seen), the image name
 * and size and the size of the volumes of the container {@code item}. Times are epoch seconds or milliseconds.
 */
final class UsageCsvReader {

    /** Column holding the TJob name. */
    private static final String TJOB_HEADER = "tjobname";
    private static final String CSV_DELIMITER = ";";
    private static final String COL_START = "start";
    private static final String COL_ITEM = "item";
    private static final String COL_IMAGE = "image";
    private static final String COL_IMAGE_BYTES = "image_bytes";
    private static final String COL_VOLUME_BYTES = "volume_bytes";
    /** The columns of the file written by {@code resourcemonitor.sh export}; the last three are optional when reading. */
    static final List<String> COLUMNS = Collections.unmodifiableList(Arrays.asList("kind",
            TJOB_HEADER, "stage", COL_ITEM, COL_START, "end", "cpu_percent", "mem_bytes", "disk_bytes", COL_IMAGE,
            COL_IMAGE_BYTES, COL_VOLUME_BYTES));
    private static final double MILLIS_THRESHOLD = 1e11; // epoch seconds are ~1.7e9, epoch ms ~1.7e12
    private static final double GB = 1024.0 * 1024 * 1024;
    private static final String KIND_PHASE = "phase";
    private static final String KIND_CONTAINER = "container";
    private static final String KIND_SAMPLE = "sample";

    private final UsageData data = new UsageData();

    private UsageCsvReader() {
    }

    static UsageData read(Path usageProfileCsv) throws IOException {
        UsageCsvReader reader = new UsageCsvReader();
        LifecycleWindows phases = new LifecycleWindows();
        try (Reader r = Files.newBufferedReader(usageProfileCsv, StandardCharsets.UTF_8)) {
            for (CSVRecord rec : format().parse(r)) {
                reader.addRecord(new Row(usageProfileCsv, rec), phases);
            }
        } catch (UncheckedIOException e) {
            // Commons CSV wraps read failures when advancing the record iterator.
            throw new IOException("Cannot parse " + usageProfileCsv + ": " + e.getCause().getMessage(), e.getCause());
        }
        phases.populate(reader.data, usageProfileCsv);
        for (Map<String, List<Sample>> byContainer : reader.data.samples.values()) {
            for (List<Sample> list : byContainer.values()) {
                list.sort((x, y) -> Double.compare(x.sec, y.sec));
            }
        }
        return reader.data;
    }

    private void addRecord(Row row, LifecycleWindows phases) throws IOException {
        String kind = row.required("kind");
        switch (kind) {
            case KIND_PHASE:
                phases.add(row.required(TJOB_HEADER), row.required(COL_ITEM), row.seconds(COL_START), row.seconds("end"));
                break;
            case KIND_CONTAINER:
                addContainer(row);
                break;
            case KIND_SAMPLE:
                addSample(row);
                break;
            default:
                throw row.error("kind", "Unknown row kind '" + kind + "'", null);
        }
    }

    private static CSVFormat format() {
        return CSVFormat.DEFAULT.builder().setDelimiter(CSV_DELIMITER).setHeader()
                .setSkipHeaderRecord(true).setIgnoreEmptyLines(true).setTrim(true).get();
    }

    private void addSample(Row row) throws IOException {
        String tjob = row.required(TJOB_HEADER);
        String container = row.required(COL_ITEM);
        Sample s = new Sample(row.seconds(COL_START), row.number("cpu_percent") / 100.0,
                row.number("mem_bytes") / GB, row.number("disk_bytes") / GB);
        data.samples.computeIfAbsent(tjob, k -> new HashMap<>())
                .computeIfAbsent(container, k -> new ArrayList<>()).add(s);
    }

    private void addContainer(Row row) throws IOException {
        String tjob = row.required(TJOB_HEADER);
        String container = row.required(COL_ITEM);
        String image = row.optional(COL_IMAGE);
        double firstSeen = row.optional(COL_START) == null ? Double.NEGATIVE_INFINITY : row.seconds(COL_START);
        ContainerInfo info = new ContainerInfo(firstSeen, image == null ? "" : image,
                row.optionalGb(COL_IMAGE_BYTES), row.optionalGb(COL_VOLUME_BYTES));
        data.containerInfo.computeIfAbsent(tjob, k -> new HashMap<>())
                .merge(container, info, (a, b) -> a.firstSeen <= b.firstSeen ? a : b);
    }

    /** Reads typed values and identifies the field when a record is invalid. */
    private static final class Row {
        private final Path source;
        private final CSVRecord csvRecord;

        Row(Path source, CSVRecord csvRecord) {
            this.source = source;
            this.csvRecord = csvRecord;
        }

        String optional(String column) {
            if (!csvRecord.isMapped(column) || !csvRecord.isSet(column) || csvRecord.get(column).isEmpty()) {
                return null;
            }
            return csvRecord.get(column);
        }

        String required(String column) throws IOException {
            String value = optional(column);
            if (value == null) {
                throw error(column, "Missing required value", null);
            }
            return value;
        }

        double number(String column) throws IOException {
            String value = required(column);
            try {
                double number = Double.parseDouble(value);
                if (Double.isFinite(number)) {
                    return number;
                }
            } catch (NumberFormatException e) {
                throw error(column, "Invalid number '" + value + "'", e);
            }
            throw error(column, "Invalid number '" + value + "'", null);
        }

        double seconds(String column) throws IOException {
            double value = number(column);
            return value > MILLIS_THRESHOLD ? value / 1000.0 : value;
        }

        double optionalGb(String column) throws IOException {
            return optional(column) == null ? 0 : number(column) / GB;
        }

        IOException error(String column, String message, Throwable cause) {
            return new IOException(message + " in " + source + ", record " + csvRecord.getRecordNumber()
                    + ", column '" + column + "'", cause);
        }
    }
}
