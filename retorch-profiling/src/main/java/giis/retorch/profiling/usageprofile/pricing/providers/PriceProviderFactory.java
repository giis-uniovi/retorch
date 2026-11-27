/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing.providers;

import giis.retorch.profiling.usageprofile.pricing.IHttpClient;
import giis.retorch.profiling.usageprofile.pricing.PriceProviderRegistry;

/** The only place that knows the concrete price providers: to add one, register it in {@link #standard(IHttpClient)}. */
public final class PriceProviderFactory {

    private PriceProviderFactory() {
    }

    /** The providers shipped with RETORCH: Azure, AWS and AWS Device Farm, plus the opt-in Oracle Cloud and IBM Cloud. */
    public static PriceProviderRegistry standard(IHttpClient http) {
        return new PriceProviderRegistry()
                .register(new AzurePrices(http))
                .register(new AwsPrices(http))
                .register(new DeviceFarmPrices(http))
                .register(new OracleCloudPrices(http))
                .register(new IbmCloudPrices(http));
    }
}
