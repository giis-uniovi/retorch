/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.orchestrator;

import giis.retorch.orchestration.config.CustomHook;
import giis.retorch.orchestration.config.RetorchPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads the optional user hooks of {@code .retorch/customscriptscode}. */
final class CustomHooks {

    private final RetorchPaths paths;

    CustomHooks(RetorchPaths paths) {
        this.paths = paths;
    }

    /** @return the content of the hook with {@code \n} line endings, or an empty string if the file does not exist */
    String read(CustomHook hook) throws IOException {
        Path file = paths.customFile(hook);
        if (!Files.exists(file)) {
            return "";
        }
        return TemplateEngine.unixLineEndings(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
    }
}
