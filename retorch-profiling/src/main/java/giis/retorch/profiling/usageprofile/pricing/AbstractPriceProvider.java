/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing;

import giis.retorch.profiling.usageprofile.dto.cost.ReservationOptionDTO;
import giis.retorch.profiling.shared.JsonUtil;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Template Method base of the price providers: it holds the plumbing that is not specific to a price list. A concrete
 * provider only declares its identity (constructor) and implements {@link #collect(String, PriceCatalog.Builder)} with its
 * own parsing:
 * <ul>
 *   <li>the catalog is built around {@link #collect} ({@link #fetch(String)} is final);</li>
 *   <li>HTTP + JSON: {@link #readJson(String)}, {@link #pages(String, String, String)} (paged APIs), {@link #open(String)};</li>
 *   <li>factories of catalog entries labelled with this provider ({@link #vm}, {@link #container}, {@link #storage},
 *       {@link #browser}).</li>
 * </ul>
 * What is specific to a family of price lists is composed, not inherited (the AWS offer files are read by package-private
 * helpers of {@code pricing.providers}). The HTTP access is the injected {@link IHttpClient}, so a provider is tested with
 * canned responses.
 */
public abstract class AbstractPriceProvider implements IPriceProvider {

    private final IHttpClient http;
    private final String id;
    private final String name;
    private final String catalogProvider;

    /**
     * @param http            the HTTP access
     * @param id              unique id (key of its regions), e.g. {@code azure}
     * @param name            name used in the warnings, e.g. {@code Azure}
     * @param catalogProvider the provider label of the entries of the catalog, e.g. {@code AWS} (Device Farm: not its own name)
     */
    protected AbstractPriceProvider(IHttpClient http, String id, String name, String catalogProvider) {
        this.http = http;
        this.id = id;
        this.name = name;
        this.catalogProvider = catalogProvider;
    }

    @Override
    public final String id() {
        return id;
    }

    @Override
    public String name() {
        return name;
    }

    /** Template method: the prices of {@code region} collected by the subclass into a new catalog. */
    @Override
    public final PriceCatalog fetch(String region) throws IOException {
        PriceCatalog.Builder out = PriceCatalog.builder();
        collect(region, out);
        return out.build();
    }

    /** The provider specific part: downloads what it needs (with the helpers below) and adds the entries to {@code out}. */
    protected abstract void collect(String region, PriceCatalog.Builder out) throws IOException;

    // ---- HTTP and JSON

    /** Opens a URL; the caller closes the stream. */
    protected final InputStream open(String url) throws IOException {
        return http.open(url);
    }

    /** The JSON document at a URL. */
    protected final JsonNode readJson(String url) throws IOException {
        try (InputStream in = http.open(url)) {
            return JsonUtil.mapper().readTree(in);
        }
    }

    /**
     * Follows a paged API: collects the elements of {@code itemsField} of every page, starting at {@code firstUrl} and
     * following the URL in {@code nextLinkField} until it is missing or empty.
     */
    protected final List<JsonNode> pages(String firstUrl, String itemsField, String nextLinkField) throws IOException {
        List<JsonNode> items = new ArrayList<>();
        String url = firstUrl;
        while (url != null && !url.isEmpty()) {
            JsonNode page = readJson(url);
            for (JsonNode item : page.path(itemsField)) {
                items.add(item);
            }
            url = page.path(nextLinkField).asText(null);
        }
        return items;
    }

    // ---- catalog entries of this provider

    /** A VM of this provider, with its reservations (may be null or empty). */
    protected final PriceCatalog.VmOffer vm(String region, String vmName, double vcpu, double memGb, double hourly,
                                            List<ReservationOptionDTO> reservations) {
        return new PriceCatalog.VmOffer(catalogProvider, region, vmName, vcpu, memGb, hourly, reservations);
    }

    /** A VM of this provider without reservations. */
    protected final PriceCatalog.VmOffer vm(String region, String vmName, double vcpu, double memGb, double hourly) {
        return vm(region, vmName, vcpu, memGb, hourly, null);
    }

    protected final PriceCatalog.ContainerRate container(String region, String service, double vcpuHour, double gbHour) {
        return new PriceCatalog.ContainerRate(catalogProvider, region, service, vcpuHour, gbHour);
    }

    protected final PriceCatalog.StorageRate storage(String region, String service, double gbMonth) {
        return new PriceCatalog.StorageRate(catalogProvider, region, service, gbMonth);
    }

    protected final PriceCatalog.BrowserRate browser(String region, String service, String rentedName, double minuteUsd) {
        return new PriceCatalog.BrowserRate(catalogProvider, region, service, rentedName, minuteUsd);
    }
}
