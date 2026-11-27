/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.shared;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Reading of the resources of the module from the classpath. */
public final class ResourceUtil {

    private ResourceUtil() {
        throw new IllegalStateException("Utility class");
    }

    /** The UTF-8 text of a classpath resource, e.g. {@code usageprofile/usageprofile.html}. */
    public static String read(String name) {
        try (InputStream in = ResourceUtil.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new ProfilingException("Resource not found on the classpath: " + name);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ProfilingException("Cannot read the resource " + name, e);
        }
    }
}
