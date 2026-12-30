/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.report;

import giis.retorch.profiling.shared.JsonUtil;
import giis.retorch.profiling.shared.ResourceUtil;
import giis.retorch.profiling.usageprofile.dto.cost.AlternativeDTO;
import giis.retorch.profiling.usageprofile.dto.report.UsageProfileDTO;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static giis.retorch.profiling.usageprofile.report.PageResources.DIR;

/** Renders the self-contained HTML page from its data and the bundled resources. */
final class UsageProfilePage {
	private UsageProfilePage() {
	}

	static String render(UsageProfileDTO data, String appIconSvg) throws IOException {
		Map<String, String> values = new LinkedHashMap<>();
		values.put("/*CSS*/", ResourceUtil.read(DIR + "usageprofile.css"));
		values.put("<!--HEADER_LOGO_SVG-->", ResourceUtil.read(DIR + "giis-logo.svg"));
		values.put("<!--FOOTER_SVG-->", ResourceUtil.read(DIR + "giis-footer.svg"));
		values.put("/*FAVICON*/", PageResources.favicon());
		values.put("/*ECHARTS*/", PageResources.inlineScript(ResourceUtil.read(DIR + "echarts.min.js")));
		values.put("/*APP*/", PageResources.inlineScript(PageResources.appScript()));
		values.put("/*I18N*/", PageResources.translations().replace("</", "<\\/"));
		values.put("/*ICONS*/", PageResources.icons(valuesOf(data, a -> a.provider),
				valuesOf(data, a -> a.kind.name()), appIconSvg).replace("</", "<\\/"));
		values.put("/*DATA*/", toJson(data).replace("</", "<\\/"));
		// Match only the original template. Inserted SVG and JSON can contain literal template markers.
		String pattern = values.keySet().stream().map(Pattern::quote).collect(Collectors.joining("|"));
		Matcher matcher = Pattern.compile(pattern).matcher(ResourceUtil.read(DIR + "usageprofile.html"));
		StringBuffer result = new StringBuffer();
		while (matcher.find()) {
			matcher.appendReplacement(result, Matcher.quoteReplacement(values.get(matcher.group())));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	/** The values of the alternatives (their providers or their kinds), sorted. */
	private static Set<String> valuesOf(UsageProfileDTO data, Function<AlternativeDTO, String> value) {
		Set<String> values = new TreeSet<>();
		for (AlternativeDTO alternative : data.alternatives) {
			values.add(value.apply(alternative));
		}
		return values;
	}

	static String toJson(UsageProfileDTO data) throws IOException {
		return JsonUtil.mapper().writeValueAsString(data);
	}
}
