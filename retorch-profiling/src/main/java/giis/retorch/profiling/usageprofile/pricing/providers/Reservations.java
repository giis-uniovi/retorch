/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.profiling.usageprofile.pricing.providers;

import giis.retorch.profiling.shared.ProfilingUtil;
import giis.retorch.profiling.usageprofile.dto.cost.ReservationOptionDTO;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Helpers shared by the providers that offer reservations (Azure and AWS). */
final class Reservations {

    private static final Pattern TERM = Pattern.compile("^(\\d+)\\s*(?:years?|yr)$", Pattern.CASE_INSENSITIVE);

    private Reservations() {
    }

    /** 1 or 3 for {@code "1 Year"}, {@code "3 Years"}, {@code "1yr"}, {@code "3yr"}; 0 for any other term. */
    static int termYears(String term) {
        Matcher m = TERM.matcher(ProfilingUtil.isBlank(term) ? "" : term.trim());
        if (!m.matches()) {
            return 0;
        }
        int years = Integer.parseInt(m.group(1));
        return years == 1 || years == 3 ? years : 0;
    }

    /** Adds the option unless there is already a cheaper one for the same (term, payment); a dearer one is replaced. */
    static void addCheapest(List<ReservationOptionDTO> options, ReservationOptionDTO candidate) {
        for (int i = 0; i < options.size(); i++) {
            ReservationOptionDTO o = options.get(i);
            if (o.termYears == candidate.termYears && o.payment == candidate.payment) {
                if (candidate.effectiveHourly < o.effectiveHourly) {
                    options.set(i, candidate);
                }
                return;
            }
        }
        options.add(candidate);
    }

    /** Sorts reservation options by term (stable). */
    static void sortByTerm(List<ReservationOptionDTO> options) {
        options.sort((a, b) -> Integer.compare(a.termYears, b.termYears));
    }
}
