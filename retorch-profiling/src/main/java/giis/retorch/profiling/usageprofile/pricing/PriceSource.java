/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing;

import giis.retorch.profiling.shared.ProfilingUtil;

import java.io.File;
import java.io.IOException;
import java.util.Properties;

/**
 * Where the prices of a usage profile come from: the providers of a registry, the cloud regions to compare and the local
 * cache of the downloaded prices. Configured fluently:
 * {@code new PriceSource(registry).setRegions("azure", "westeurope").setCacheFile("p.json").setMaxAgeHours(24)}.
 * Regions are comma separated lists (e.g. {@code westeurope,northeurope}); a blank list disables the provider.
 */
public class PriceSource {

    /** System property prefix of the regions of an opt-in provider: {@code usageprofile-regions-<id>}. */
    static final String REGIONS_PROPERTY_PREFIX = "usageprofile-regions-";
    private static final long MILLIS_PER_HOUR = 3600_000L;

    private final PriceProviderRegistry registry;
    private ProviderRegions regions = ProviderRegions.none();
    private File cacheFile = new File("prices-cache.json");
    private int maxAgeHours = 24;

    /** @param registry the providers to fetch from (mandatory) */
    public PriceSource(PriceProviderRegistry registry) {
        if (registry == null) {
            throw new IllegalArgumentException("A price source needs a provider registry");
        }
        this.registry = registry;
    }

    /** The regions (comma separated; blank = disabled) of provider {@code providerId}. */
    public PriceSource setRegions(String providerId, String commaSeparatedRegions) {
        regions = regions.with(providerId, commaSeparatedRegions);
        return this;
    }

    /** The JSON file where the prices are cached. */
    public PriceSource setCacheFile(String path) {
        this.cacheFile = new File(path);
        return this;
    }

    /** Hours before the cached prices are downloaded again. */
    public PriceSource setMaxAgeHours(int hours) {
        this.maxAgeHours = hours;
        return this;
    }

    /**
     * Also reads, for every opt-in provider of the registry, its regions from the property
     * {@code usageprofile-regions-<id>} of {@code props} (e.g. {@code usageprofile-regions-ibm=us-south,eu-de}); a property
     * that is missing or blank leaves the provider as configured by {@link #setRegions}. It does not read {@code System}:
     * the caller passes the properties (normally {@code System.getProperties()}).
     */
    public PriceSource setRegionsFromSystemProperties(Properties props) {
        for (IPriceProvider p : registry.providers()) {
            String value = p.optional() ? props.getProperty(REGIONS_PROPERTY_PREFIX + p.configId()) : null;
            if (!ProfilingUtil.isBlank(value)) {
                regions = regions.with(p.configId(), value);
            }
        }
        return this;
    }

    /** The regions configured so far. */
    public ProviderRegions regions() {
        return regions;
    }

    /** The prices of the configured regions, from the cache when it is fresh and was built for the same regions. */
    public PriceCatalog load() throws IOException {
        return new PricingFetcher(registry).fetchOrLoad(regions, cacheFile, maxAgeHours * MILLIS_PER_HOUR);
    }
}
