/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.orchestrator;

import giis.retorch.orchestration.config.CustomHook;
import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Prepares script template values from configuration and optional hooks. */
final class ScriptTemplateParameters {

	private final RetorchConfig config;
	private final RetorchPaths paths;
	private final String sutName;
	private final CustomHooks hooks;

	ScriptTemplateParameters(RetorchConfig config, RetorchPaths paths, String systemName) {
		this.config = config;
		this.paths = paths;
		this.sutName = safeToken(systemName);
		this.hooks = new CustomHooks(paths);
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
		mapValues.put("${CUSTOM_USAGEPROFILE_COMMANDS}", hooks.read(CustomHook.USAGE_PROFILE));
		mapValues.put("${AZURE_REGION_PLACEHOLDER}", config.azureRegion());
		mapValues.put("${AWS_REGION_PLACEHOLDER}", config.awsRegion());
		mapValues.put("${OPTIONAL_JAVA_OPTIONS_COMMANDS}", javaOptionsCommands());
		mapValues.put("${CUSTOM_SETUP_TJOB_COMMANDS}", hooks.read(CustomHook.TJOB_SETUP));
		mapValues.put("${CUSTOM_TEARDOWN_TJOB_COMMANDS}", hooks.read(CustomHook.TJOB_TEARDOWN));
		mapValues.put("${PROFILING_START_COMMAND}", monitorCommand("start \"$1\""));
		mapValues.put("${PROFILING_STOP_COMMAND}", monitorCommand("stop \"$1\""));
		mapValues.put("${OPTIONAL_BROWSER_IMAGES_CONFIGURED}", config.browserContainerImages()
				.map(images -> "BROWSER_IMAGES_CONFIGURED='" + images + "'").orElse(""));
		return mapValues;
	}

	/**
	 * Shell lines that pass system properties to the java call of {@code generateusageprofile.sh}, by wrapping
	 * {@code java} in a function: the regions of the extra price providers ({@code price-providers}) as
	 * {@code -Dusageprofile-regions-<id>=<regions>} and a custom {@code browser-resource-pattern} as
	 * {@code -Dusageprofile-browser-resources='<regex>'}. Empty (so the line disappears and the script is unchanged) when
	 * neither is configured.
	 */
	private String javaOptionsCommands() {
		StringBuilder comments = new StringBuilder();
		StringBuilder options = new StringBuilder();
		Map<String, String> providers = config.priceProviders();
		if (!providers.isEmpty()) {
			comments.append("# Extra price providers (price-providers in retorchCI.properties): their regions go to the profiling tool\n");
			providers.forEach((id, regions) -> options.append(" -Dusageprofile-regions-").append(id).append('=').append(regions));
		}
		String browserPattern = config.browserResourcePattern().pattern();
		if (!RetorchConfig.DEFAULT_BROWSER_RESOURCE_PATTERN.equals(browserPattern)) {
			comments.append("# Browser resources (browser-resource-pattern in retorchCI.properties)\n");
			// the allowed characters of the pattern exclude the single quote
			options.append(" -Dusageprofile-browser-resources='").append(browserPattern).append('\'');
		}
		return options.length() == 0 ? "" : comments + "java() { command java" + options + " \"$@\"; }";
	}

	/** The {@code resourcemonitor.sh} call, or nothing (so the line disappears) without profiling. */
	private String monitorCommand(String arguments) {
		return config.profiling() ? "\"$SCRIPTS_FOLDER/resourcemonitor.sh\" " + arguments : "";
	}

	Map<String, String> coi(String firstTJobName) throws IOException {
		Map<String, String> mapValues = new HashMap<>();
		mapValues.put("${FIRST_TJOB_NAME}", firstTJobName);
		mapValues.put("${CUSTOM_SETUP_COI_COMMANDS}", hooks.read(CustomHook.COI_SETUP));
		mapValues.put("${CUSTOM_TEARDOWN_COI_COMMANDS}", hooks.read(CustomHook.COI_TEARDOWN));
		mapValues.put("${PROFILING_EXPORT_COMMAND}", monitorCommand("export"));
		mapValues.put("${PROFILING_START_BROWSERS_COMMAND}", monitorCommand("startbrowsers"));
		mapValues.put("${PROFILING_STOP_BROWSERS_COMMAND}", monitorCommand("stopbrowsers"));
		return mapValues;
	}

}
