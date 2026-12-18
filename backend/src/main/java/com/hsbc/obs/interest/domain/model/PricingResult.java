package com.hsbc.obs.interest.domain.model;

import java.math.BigDecimal;

/** Layer-by-layer rate composition result (FR-02). */
public record PricingResult(
        String sourceRateCode,
        BigDecimal sourceRate,
        BigDecimal marginPct,
        BigDecimal marginAdditive,
        BigDecimal baseRate,
        BigDecimal variancePct,
        BigDecimal tierSpread,
        BigDecimal bonusSpread,
        BigDecimal derivedRate,
        BigDecimal floorRate,
        BigDecimal capRate,
        BigDecimal appliedRate,
        boolean clamped,
        boolean fallbackApplied) {

    /** Returns a copy with the applied rate replaced (used for NCI exemption clamping). */
    public PricingResult withAppliedRate(BigDecimal newAppliedRate) {
        return new PricingResult(sourceRateCode, sourceRate, marginPct, marginAdditive, baseRate,
                variancePct, tierSpread, bonusSpread, derivedRate, floorRate, capRate,
                newAppliedRate, true, fallbackApplied);
    }
}
