package com.hsbc.obs.interest.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Complete calculation outcome, including the audit breakdown surfaced by the console. */
public record CalculationResult(
        String accountId,
        String currency,
        LocalDate calculationDate,
        String resolvedSchemeId,
        Enums.DayOption dayCountMethod,
        int daysInYear,
        int elapsedDays,
        Enums.TierMethod tierMethod,
        Enums.CalcMode calcMode,
        BigDecimal appliedRate,
        LocatedTier locatedTier,
        String dailyRateFactor,
        String rawCalculatedAmount,
        BigDecimal dailyAccrualStored,
        BigDecimal displayAmount,
        Enums.InterestType interestType,
        BigDecimal nciFee,
        String reconciliationStatus,
        String exceptionCode,
        List<String> warnings,
        Breakdown breakdown) {

    public record LocatedTier(int tierIndex, BigDecimal lower, BigDecimal upper, BigDecimal rate) {
    }

    public record Resolution(String winner, List<ResolutionStep> chain) {
    }

    public record ResolutionStep(String rule, String candidate, boolean applied, String reason) {
    }

    public record FactorInfo(String dayOption, int denominator, int elapsedDays,
                             String dailyFactor, String compoundFactor, BigDecimal openingAccrualBasis) {
    }

    public record Segment(LocalDate from, LocalDate to, int days, BigDecimal appliedRate, BigDecimal amount) {
    }

    public record SliceResult(int index, BigDecimal lower, BigDecimal upper, BigDecimal rate,
                              BigDecimal sliceBalance, BigDecimal amount) {
    }

    public record Amounts(String raw, BigDecimal stored, BigDecimal display) {
    }

    public record Breakdown(Resolution resolution, PricingResult pricing, List<SliceResult> tierSlices,
                            FactorInfo factor, List<Segment> segments, Amounts amounts) {
    }
}
