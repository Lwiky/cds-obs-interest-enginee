package com.hsbc.obs.interest.domain.pricing;

import java.math.BigDecimal;
import java.time.LocalDate;

/** MARKET_RATE_FIXING record (FR-02 Layer 1). */
public record Fixing(
        String rateCode,
        LocalDate fixingDate,
        String tenor,
        BigDecimal bidRate,
        BigDecimal offerRate,
        BigDecimal appliedRate,
        String status,
        String fallbackRateCode) {

    public static Fixing of(String code, LocalDate date, BigDecimal rate) {
        return new Fixing(code, date, "O/N", rate, rate, rate, "ACTIVE", null);
    }
}
