/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing;

import com.fasterxml.jackson.core.JsonProcessingException;
import giis.retorch.profiling.shared.JsonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;

/** The local JSON file where the fetched prices are kept; it reads and writes the {@link PriceCatalog} (schema version 3). */
final class PriceCache {

    private static final Logger log = LoggerFactory.getLogger(PriceCache.class);
    private final File file;

    PriceCache(File file) {
        this.file = file;
    }

    /**
     * The cached catalog, or null if there is none, it is not valid JSON (e.g. truncated), it has another schema version
     * or it was built for other regions.
     */
    PriceCatalog load(String regionsKey) throws IOException {
        if (!file.exists()) {
            return null;
        }
        PriceCatalog cached;
        try {
            cached = JsonUtil.mapper().readValue(file, PriceCatalog.class);
        } catch (JsonProcessingException e) {
            log.warn("The cached prices in {} cannot be read, ignoring the cache: {}", file, e.getMessage());
            return null;
        }
        if (cached == null) {
            return null;
        }
        if (cached.schemaVersion != PriceCatalog.SCHEMA_VERSION) {
            log.info("The cached prices have an old format (version {}), ignoring the cache", cached.schemaVersion);
            return null;
        }
        if (regionsKey.equals(cached.regionsKey)) {
            return cached;
        }
        log.info("The cached prices were fetched for other regions, ignoring the cache");
        return null;
    }

    void save(PriceCatalog catalog) throws IOException {
        File parent = file.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create " + parent);
        }
        JsonUtil.writePretty(file, catalog);
    }

    @Override
    public String toString() {
        return file.toString();
    }
}
