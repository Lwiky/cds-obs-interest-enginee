package com.hsbc.obs.interest.domain.precision;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * FR-07 precision contract. All truncation is toward zero (RoundingMode.DOWN),
 * which is the financial meaning of "truncated" for signed NCI amounts.
 */
public final class Precision {

    public static final int FACTOR_SCALE = 14;
    public static final int ACCRUAL_SCALE = 5;
    public static final int DISPLAY_SCALE = 2;
    public static final int RATE_SCALE = 10;

    public static final MathContext EXTENDED = new MathContext(40, RoundingMode.HALF_UP);

    private Precision() {
    }

    public static BigDecimal trunc(BigDecimal value, int scale) {
        return value.setScale(scale, RoundingMode.DOWN);
    }

    public static BigDecimal trunc14(BigDecimal value) {
        return trunc(value, FACTOR_SCALE);
    }

    public static BigDecimal trunc5(BigDecimal value) {
        return trunc(value, ACCRUAL_SCALE);
    }

    public static BigDecimal round2(BigDecimal value) {
        return value.setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal divide(BigDecimal dividend, BigDecimal divisor) {
        return dividend.divide(divisor, EXTENDED);
    }

    public static BigDecimal rate(BigDecimal value) {
        return value.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    public static String plain(BigDecimal value, int scale) {
        return value.setScale(scale, RoundingMode.DOWN).toPlainString();
    }
}
