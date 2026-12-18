package com.hsbc.obs.interest.domain.daycount;

import com.hsbc.obs.interest.domain.model.Enums.DayOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** FR-06: denominators, 30/360 and calendar day counts. */
class DayCountConventionTest {

    @Test
    @DisplayName("denominators follow A/B/C/E")
    void denominators() {
        assertThat(DayCount.denominator(DayOption.A, LocalDate.of(2024, 7, 15))).isEqualTo(360);
        assertThat(DayCount.denominator(DayOption.B, LocalDate.of(2024, 7, 15))).isEqualTo(360);
        assertThat(DayCount.denominator(DayOption.C, LocalDate.of(2024, 7, 15))).isEqualTo(366);
        assertThat(DayCount.denominator(DayOption.C, LocalDate.of(2025, 7, 15))).isEqualTo(365);
        assertThat(DayCount.denominator(DayOption.E, LocalDate.of(2024, 7, 15))).isEqualTo(365);
    }

    @Test
    @DisplayName("Method A counts a full month as 30 days")
    void methodACountsThirtyDays() {
        assertThat(DayCount.days(DayOption.A, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)))
                .isEqualTo(30);
        assertThat(DayCount.days(DayOption.C, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)))
                .isEqualTo(30);
    }

    @Test
    @DisplayName("Method A analytical accrual reproduces the contractual 500.00")
    void methodAAnalyticAccrual() {
        BigDecimal raw = DayCount.analyticAccrual(new BigDecimal("100000.00"),
                new BigDecimal("0.06"), 30, 360);
        assertThat(raw).isEqualByComparingTo("500");
    }

    @Test
    @DisplayName("weekend interval is three calendar days")
    void weekendInterval() {
        assertThat(DayCount.days(DayOption.C, LocalDate.of(2021, 11, 5), LocalDate.of(2021, 11, 8)))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("daily factor is truncated to 14 decimals")
    void dailyFactorPrecision() {
        assertThat(DayCount.dailyFactor(new BigDecimal("0.07"), DayOption.C, LocalDate.of(2001, 2, 3)))
                .isEqualByComparingTo("0.00019178082191");
        assertThat(DayCount.dailyFactor(new BigDecimal("0.05"), DayOption.C, LocalDate.of(2024, 7, 15)))
                .isEqualByComparingTo("0.00013661202185");
    }
}
