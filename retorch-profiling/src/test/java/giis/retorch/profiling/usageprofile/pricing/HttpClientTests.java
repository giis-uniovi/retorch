/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/** The standard {@link IHttpClient} with fake connections (see {@code fake.Handler}): no network. */
public class HttpClientTests {

    @Test
    public void testStandardClientHasTimeoutsAndOnlyAcceptsSuccessfulResponses() throws IOException {
        String property = "java.protocol.handler.pkgs";
        String previous = System.getProperty(property);
        System.setProperty(property, "giis.retorch.profiling.usageprofile.pricing");
        try {
            IHttpClient http = IHttpClient.standard();
            try (BufferedReader body = new BufferedReader(
                    new InputStreamReader(http.open("fake://host/prices?page=2"), StandardCharsets.UTF_8))) {
                assertEquals("15000 120000 application/json", body.readLine());
            }
            IOException e = assertThrows(IOException.class, () -> http.open("fake://host/missing?page=2"));
            assertEquals("HTTP 404 from fake://host/missing", e.getMessage());
        } finally {
            if (previous == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, previous);
            }
        }
    }
}
