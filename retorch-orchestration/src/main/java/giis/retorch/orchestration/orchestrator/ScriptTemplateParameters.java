/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.orchestrator;

import giis.retorch.orchestration.config.CustomHook;
import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Prepares script template values from configuration and optional hooks. */
final class ScriptTemplateParameters {

	private final RetorchConfig config;
	private final RetorchPaths paths;
	private final String sutName;

	ScriptTemplateParameters(RetorchConfig config, RetorchPaths paths, String systemName) {
		this.config = config;
		this.paths = paths;
		this.sutName = safeToken(systemName);
	}

	/** Replaces unsafe characters in the SUT name and supplies the default name for empty input. */
	private static String safeToken(String text) {
		String safe = text == null ? "" : text.replaceAll("[^A-Za-z0-9._-]", "_");
		return safe.isEmpty() ? "sut" : safe;
	}

	Map<String, String> tjob(List<String> browserTJobs) throws IOException {
		Map<String, String> mapValues = new HashMap<>();
		mapValues.put("${SUT-WAIT-HTML}", config.sutWaitHtml());
		mapValues.put("${SUT-WAIT-INTERVAL}", String.valueOf(config.sutWaitInterval()));
		mapValues.put("${SUT-WAIT-LIMIT}", String.valueOf(config.sutWaitLimit()));
		mapValues.put("${SUT_NAME_PLACEHOLDER}", sutName);
		for (String id : browserTJobs) {
			if (!id.matches("[A-Za-z0-9._-]+")) {
				throw new IllegalStateException("The TJob id '" + id + "' cannot be written in the scripts");
			}
		}
		mapValues.put("${BROWSER_TJOBS_PLACEHOLDER}", String.join(" ", browserTJobs));
		mapValues.put("${PROFILING_JAR_URL_PLACEHOLDER}", config.profilingJarUrl());
		mapValues.put("${CUSTOM_USAGEPROFILE_COMMANDS}", getCustomContent(CustomHook.USAGE_PROFILE));
		mapValues.put("${AZURE_REGION_PLACEHOLDER}", config.azureRegion());
		mapValues.put("${AWS_REGION_PLACEHOLDER}", config.awsRegion());
		mapValues.put("${OPTIONAL_PRICE_PROVIDERS_COMMANDS}", priceProvidersCommands());
		mapValues.put("${CUSTOM_SETUP_TJOB_COMMANDS}", getCustomContent(CustomHook.TJOB_SETUP));
		mapValues.put("${CUSTOM_TEARDOWN_TJOB_COMMANDS}", getCustomContent(CustomHook.TJOB_TEARDOWN));
		boolean profiling = config.profiling();
		mapValues.put("${PROFILING_START_COMMAND}", profiling ? "\"$SCRIPTS_FOLDER/resourcemonitor.sh\" start \"$1\"" : "");
		mapValues.put("${PROFILING_STOP_COMMAND}", profiling ? "\"$SCRIPTS_FOLDER/resourcemonitor.sh\" stop \"$1\"" : "");
		mapValues.put("${OPTIONAL_BROWSER_IMAGES_CONFIGURED}", config.browserContainerImages()
				.map(images -> "BROWSER_IMAGES_CONFIGURED='" + images + "'").orElse(""));
		return mapValues;
	}

	/**
	 * Shell lines that pass the regions of the extra price providers ({@code price-providers}) to the java call of
	 * {@code generateusageprofile.sh} as {@code -Dusageprofile-regions-<id>=<regions>}, by wrapping {@code java} in a
	 * function; empty (so the line disappears and the script is unchanged) when there are none.
	 */
	private String priceProvidersCommands() {
		StringBuilder options = new StringBuilder();
		for (Map.Entry<String, String> provider : config.priceProviders().entrySet()) {
			options.append(" -Dusageprofile-regions-").append(provider.getKey()).append('=').append(provider.getValue());
		}
		if (options.length() == 0) {
			return "";
		}
		return "# Extra price providers (price-providers in retorchCI.properties): their regions go to the profiling tool\n"
				+ "java() { command java" + options + " \"$@\"; }";
	}

	Map<String, String> coi(String firstTJobName) throws IOException {
		Map<String, String> mapValues = new HashMap<>();
		mapValues.put("${FIRST_TJOB_NAME}", firstTJobName);
		mapValues.put("${CUSTOM_SETUP_COI_COMMANDS}", getCustomContent(CustomHook.COI_SETUP));
		mapValues.put("${CUSTOM_TEARDOWN_COI_COMMANDS}", getCustomContent(CustomHook.COI_TEARDOWN));
		mapValues.put("${PROFILING_EXPORT_COMMAND}", config.profiling()
				? "\"$SCRIPTS_FOLDER/resourcemonitor.sh\" export" : "");
		mapValues.put("${PROFILING_START_BROWSERS_COMMAND}", config.profiling()
				? "\"$SCRIPTS_FOLDER/resourcemonitor.sh\" startbrowsers" : "");
		mapValues.put("${PROFILING_STOP_BROWSERS_COMMAND}", config.profiling()
				? "\"$SCRIPTS_FOLDER/resourcemonitor.sh\" stopbrowsers" : "");
		return mapValues;
	}

	private String getCustomContent(CustomHook hook) throws IOException {
		Path path = paths.customFile(hook);
		return Files.exists(path) ? EnvFileWriter.readUnixText(path) : "";
	}
}
