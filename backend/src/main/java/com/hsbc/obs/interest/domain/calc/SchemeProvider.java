package com.hsbc.obs.interest.domain.calc;

import com.hsbc.obs.interest.domain.model.CalculationResult;
import com.hsbc.obs.interest.domain.model.SchemeSpec;

import java.time.LocalDate;
import java.util.List;

/** Resolves the scheme active for an account on a date (FR-01 seam). */
public interface SchemeProvider {

    Resolved resolve(String accountId, LocalDate date);

    record Resolved(SchemeSpec scheme, CalculationResult.Resolution resolution) {
    }

    static SchemeProvider fixed(SchemeSpec scheme) {
        CalculationResult.Resolution resolution = new CalculationResult.Resolution(
                "SIMULATION_OVERRIDE",
                List.of(
                        new CalculationResult.ResolutionStep("ACCOUNT_SCHEME_OVERRIDE",
                                scheme.schemeId(), true, "explicit scheme selected for this calculation"),
                        new CalculationResult.ResolutionStep("ACCOUNT_TIER_OVERRIDE",
                                scheme.schemeId(), false, "not applicable to simulation"),
                        new CalculationResult.ResolutionStep("CUSTOMER_SEGMENT_SCHEME",
                                scheme.schemeId(), false, "superseded by explicit selection"),
                        new CalculationResult.ResolutionStep("PRODUCT_DEFAULT_SCHEME",
                                scheme.schemeId(), false, "superseded by explicit selection")));
        return (accountId, date) -> new Resolved(scheme, resolution);
    }
}
