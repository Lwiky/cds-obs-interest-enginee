package com.hsbc.obs.interest.domain.daycount;

import com.hsbc.obs.interest.domain.model.Enums.DayOption;
import com.hsbc.obs.interest.domain.precision.Precision;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Year;
import java.time.temporal.ChronoUnit;

/** FR-06 day-count conventions A, B, C and E. */
public final class DayCount {

    private DayCount() {
    }

    public static int denominator(DayOption option, LocalDate onDate) {
        return switch (option) {
            case A, B -> 360;
            case C -> Year.isLeap(onDate.getYear()) ? 366 : 365;
            case E -> 365;
        };
    }

    public static BigDecimal dailyFactor(BigDecimal annualRate, DayOption option, LocalDate onDate) {
        return Precision.trunc14(Precision.divide(annualRate, BigDecimal.valueOf(denominator(option, onDate))));
    }

    /** Number of accrual days in {@code [from, toExclusive)} for the convention. */
    public static long days(DayOption option, LocalDate from, LocalDate toExclusive) {
        if (option == DayOption.A) {
            return ismaThirty360Days(from, toExclusive);
        }
        return ChronoUnit.DAYS.between(from, toExclusive);
    }

    /**
     * ISMA/ISDA 30/360 (D11): 30 days per month, 360 per year. A 30-day month
     * (e.g. 1 Jan to 31 Jan) yields exactly 30.
     */
    static long ismaThirty360Days(LocalDate from, LocalDate toExclusive) {
        int d1 = from.getDayOfMonth();
        int d2 = toExclusive.getDayOfMonth();
        if (d1 == 31) {
            d1 = 30;
        }
        if (d2 == 31 && d1 == 30) {
            d2 = 30;
        }
        long months = 12L * (toExclusive.getYear() - from.getYear())
                + (toExclusive.getMonthValue() - from.getMonthValue());
        return 30L * months + (d2 - d1);
    }

    /**
     * Method A analytical accrual (D01/C-01): the contractual 30/360 result must be
     * exact, so no 14-decimal factor truncation is applied on this path.
     */
    public static BigDecimal analyticAccrual(BigDecimal basis, BigDecimal annualRate, long days, int denominator) {
        BigDecimal numerator = basis.multiply(annualRate).multiply(BigDecimal.valueOf(days));
        return Precision.divide(numerator, BigDecimal.valueOf(denominator));
    }
}
