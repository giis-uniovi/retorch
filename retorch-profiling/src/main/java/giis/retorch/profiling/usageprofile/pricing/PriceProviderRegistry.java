/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The price providers known to the fetcher, in the order they are queried (and their warnings reported). It only registers
 * them and computes the cache key; it knows no concrete provider (the standard set is built by
 * {@code giis.retorch.profiling.usageprofile.pricing.providers.PriceProviderFactory}).
 */
public final class PriceProviderRegistry {

    private final List<IPriceProvider> providers = new ArrayList<>();

    /** Adds a provider; its id must be unique. Returns this, to chain. */
    public PriceProviderRegistry register(IPriceProvider provider) {
        for (IPriceProvider p : providers) {
            if (p.id().equals(provider.id())) {
                throw new IllegalArgumentException("Price provider id already registered: " + provider.id());
            }
        }
        providers.add(provider);
        return this;
    }

    /** The registered providers, in registration order. */
    public List<IPriceProvider> providers() {
        return Collections.unmodifiableList(providers);
    }

    /**
     * The cache key of a region configuration: {@code azure=a,b;aws=c}, one entry per region setting
     * ({@link IPriceProvider#configId()}) in registration order (an {@link IPriceProvider#optional() optional} provider only when it has regions), so a provider that is added or whose regions change
     * invalidates the cache.
     */
    public String regionsKey(ProviderRegions config) {
        Set<String> ids = new LinkedHashSet<>();
        for (IPriceProvider p : providers) {
            if (!p.optional() || !config.regions(p.configId()).isEmpty()) {
                ids.add(p.configId());
            }
        }
        List<String> parts = new ArrayList<>();
        for (String id : ids) {
            parts.add(id + "=" + String.join(",", config.regions(id)));
        }
        return String.join(";", parts);
    }
}
