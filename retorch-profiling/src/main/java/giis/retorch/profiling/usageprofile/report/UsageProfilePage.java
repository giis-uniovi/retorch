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
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

import static giis.retorch.profiling.usageprofile.report.PageResources.DIR;

/** Renders the self-contained HTML page from its data and the bundled resources. */
final class UsageProfilePage {
	private UsageProfilePage() {
	}

	static String render(UsageProfileDTO data, String appIconSvg) throws IOException {
		// Insert user JSON after every other placeholder has been filled.
		return ResourceUtil.read(DIR + "usageprofile.html")
				.replace("/*CSS*/", ResourceUtil.read(DIR + "usageprofile.css"))
				.replace("<!--HEADER_LOGO_SVG-->", ResourceUtil.read(DIR + "giis-logo.svg"))
				.replace("<!--FOOTER_SVG-->", ResourceUtil.read(DIR + "giis-footer.svg"))
				.replace("/*FAVICON*/", PageResources.favicon())
				.replace("/*ECHARTS*/", PageResources.inlineScript(ResourceUtil.read(DIR + "echarts.min.js")))
				.replace("/*APP*/", PageResources.inlineScript(PageResources.appScript()))
				.replace("/*I18N*/", PageResources.translations().replace("</", "<\\/"))
				.replace("/*ICONS*/", PageResources.icons(valuesOf(data, a -> a.provider),
						valuesOf(data, a -> a.kind.name()), appIconSvg).replace("</", "<\\/"))
				.replace("/*DATA*/", toJson(data).replace("</", "<\\/"));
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
