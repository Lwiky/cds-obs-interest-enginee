package com.hsbc.obs.interest.domain.model;

import java.math.BigDecimal;

/**
 * One cell of the two-dimensional tier matrix: a TRB band crossed with a balance band.
 * A null {@code trbUpper} or {@code balUpper} means the band is open-ended.
 * {@code sourceRateCode} overrides the scheme base-rate code for this cell (tier override).
 */
public record TierCell(
        int index,
        BigDecimal trbLower,
        BigDecimal trbUpper,
        BigDecimal balLower,
        BigDecimal balUpper,
        String sourceRateCode,
        BigDecimal baseSpread,
        BigDecimal pctVariance,
        BigDecimal bonusSpread,
        BigDecimal minRate,
        BigDecimal maxRate) {

    static final BigDecimal ZERO = BigDecimal.ZERO;

    public TierCell {
        baseSpread = baseSpread == null ? ZERO : baseSpread;
        pctVariance = pctVariance == null ? ZERO : pctVariance;
        bonusSpread = bonusSpread == null ? ZERO : bonusSpread;
        trbLower = trbLower == null ? ZERO : trbLower;
        balLower = balLower == null ? ZERO : balLower;
    }

    public boolean balanceWithin(BigDecimal balance) {
        return balance.compareTo(balLower) >= 0
                && (balUpper == null || balance.compareTo(balUpper) <= 0);
    }

    public boolean trbWithin(BigDecimal trb) {
        return trb.compareTo(trbLower) >= 0
                && (trbUpper == null || trb.compareTo(trbUpper) <= 0);
    }

    public BigDecimal bandLower() {
        return balLower;
    }

    public BigDecimal bandUpperOr(BigDecimal fallback) {
        return balUpper == null ? fallback : balUpper;
    }

    public String trbKey() {
        return trbLower + ".." + trbUpper;
    }
}
