/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing.providers;

import giis.retorch.profiling.shared.JsonUtil;
import giis.retorch.profiling.usageprofile.dto.cost.ReservationOptionDTO;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Streaming reader of the AWS-style offer files (sections {@code products}, {@code terms.OnDemand} and
 * {@code terms.Reserved}), which are too big to be loaded as a tree. Used by {@link AwsPrices}, {@link DeviceFarmPrices}
 * and {@link AwsReservations}.
 */
final class AwsOfferReader {

    /** Attribute of an AWS product that tells what is billed, e.g. {@code EU-Fargate-GB-Hours}. */
    static final String USAGE_TYPE = "usagetype";

    private AwsOfferReader() {
    }

    /** The value of an attribute of a product, or "" if it has none. */
    static String attr(JsonNode product, String name) {
        return product.path("attributes").path(name).asText("");
    }

    /**
     * Reads an offer file in streaming and returns, for each product accepted by the filter, the product and its
     * on-demand price (USD per unit) - the files are too big to be loaded as a tree.
     */
    static Map<JsonNode, Double> readOffer(InputStream in, Predicate<JsonNode> filter) throws IOException {
        return readOffer(in, filter, null);
    }

    /**
     * Same as {@link #readOffer(InputStream, Predicate)} and, if {@code reserved} is not null, also fills it with the
     * reservation options of the accepted products (section {@code terms.Reserved}, which follows {@code OnDemand}).
     */
    static Map<JsonNode, Double> readOffer(InputStream in, Predicate<JsonNode> filter,
                                           Map<JsonNode, List<ReservationOptionDTO>> reserved) throws IOException {
        Map<String, JsonNode> products = new HashMap<>();
        Map<JsonNode, Double> priced = new LinkedHashMap<>();
        try (JsonParser parser = new JsonFactory(JsonUtil.mapper()).createParser(in)) {
            while (parser.nextToken() != null) {
                if (parser.currentToken() != JsonToken.FIELD_NAME) {
                    continue;
                }
                String field = parser.currentName();
                if ("products".equals(field)) {
                    readProducts(parser, filter, products);
                } else if ("OnDemand".equals(field)) {
                    readTerms(parser, products, (product, terms) -> addPrice(product, terms, priced));
                } else if (reserved != null && "Reserved".equals(field)) {
                    readTerms(parser, products, (product, terms) -> addReservations(product, terms, reserved));
                }
            }
        }
        return priced;
    }

    private static void addPrice(JsonNode product, JsonNode terms, Map<JsonNode, Double> priced) {
        Double price = firstUsdPrice(terms);
        if (price != null) {
            priced.put(product, price);
        }
    }

    private static void addReservations(JsonNode product, JsonNode terms,
                                        Map<JsonNode, List<ReservationOptionDTO>> reserved) {
        List<ReservationOptionDTO> options = AwsReservations.options(terms);
        if (!options.isEmpty()) {
            reserved.put(product, options);
        }
    }

    /** Positioned on the "products" field: keeps, by sku, the products accepted by the filter. */
    private static void readProducts(JsonParser parser, Predicate<JsonNode> filter, Map<String, JsonNode> products)
            throws IOException {
        parser.nextToken();
        while (parser.nextToken() == JsonToken.FIELD_NAME) {
            String sku = parser.currentName();
            parser.nextToken();
            JsonNode product = JsonUtil.mapper().readTree(parser);
            if (filter.test(product)) {
                products.put(sku, product);
            }
        }
    }

    /** Reads accepted SKU terms and skips all other subtrees without loading them. */
    private static void readTerms(JsonParser parser, Map<String, JsonNode> products,
                                  BiConsumer<JsonNode, JsonNode> accept) throws IOException {
        parser.nextToken();
        while (parser.nextToken() == JsonToken.FIELD_NAME) {
            String sku = parser.currentName();
            parser.nextToken();
            JsonNode product = products.get(sku);
            if (product == null) {
                parser.skipChildren();
            } else {
                accept.accept(product, JsonUtil.mapper().readTree(parser));
            }
        }
    }

    /** The first price in USD of the terms of a sku, or null if it has none. */
    static Double firstUsdPrice(JsonNode skuTerms) {
        for (JsonNode term : skuTerms) {
            for (JsonNode dim : term.path("priceDimensions")) {
                double usd = dim.path("pricePerUnit").path("USD").asDouble(-1);
                if (usd >= 0) {
                    return usd;
                }
            }
        }
        return null;
    }
}
