/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing.fake;

import giis.retorch.profiling.Base;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;

/**
 * The connections of the {@code fake://} urls, for {@code HttpClientTests}: there is no network and the body is the
 * configuration of the connection. Java finds it by its name, {@code <package>.<protocol>.Handler}.
 */
public class Handler extends URLStreamHandler {

    @Override
    protected URLConnection openConnection(URL url) {
        return new HttpURLConnection(url) {
            @Override
            public void connect() {
                // there is no network
            }

            @Override
            public void disconnect() {
                // there is no network
            }

            @Override
            public boolean usingProxy() {
                return false;
            }

            @Override
            public int getResponseCode() {
                return url.getPath().contains("missing") ? 404 : 200;
            }

            @Override
            public InputStream getInputStream() throws IOException {
                return Base.stream(getConnectTimeout() + " " + getReadTimeout() + " " + getRequestProperty("Accept"));
            }
        };
    }
}
