package com.hsbc.obs.interest.domain.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * Interest scheme definition (FRD INTEREST_SCHEME_DEF + its tier matrix).
 * {@code marginPct} is the Layer-2 multiplier (0.9 = 90%), {@code marginAdditive} the additive spread.
 */
public record SchemeSpec(
        String schemeId,
        String name,
        Enums.CalcMode calcMode,
        Enums.TierMethod tierMethod,
        Enums.DayOption dayOption,
        String baseRateCode,
        BigDecimal marginPct,
        BigDecimal marginAdditive,
        BigDecimal minRate,
        BigDecimal maxRate,
        String fallbackRateCode,
        List<TierCell> cells) {

    public SchemeSpec {
        marginPct = marginPct == null ? BigDecimal.ZERO : marginPct;
        marginAdditive = marginAdditive == null ? BigDecimal.ZERO : marginAdditive;
        cells = cells == null ? List.of() : List.copyOf(cells);
    }

    public SchemeSpec withCells(List<TierCell> newCells) {
        return new SchemeSpec(schemeId, name, calcMode, tierMethod, dayOption, baseRateCode,
                marginPct, marginAdditive, minRate, maxRate, fallbackRateCode, newCells);
    }
}
