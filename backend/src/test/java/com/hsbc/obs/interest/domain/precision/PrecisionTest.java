package com.hsbc.obs.interest.domain.precision;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** FR-07: truncation toward zero, half-up presentment. */
class PrecisionTest {

    @Test
    @DisplayName("trunc14 truncates toward zero for positive values")
    void truncatesPositiveFactor() {
        assertThat(Precision.trunc14(new BigDecimal("0.00019178082191803")))
                .isEqualByComparingTo("0.00019178082191");
    }

    @Test
    @DisplayName("trunc14 truncates toward zero for negative NCI values")
    void truncatesNegativeFactor() {
        assertThat(Precision.trunc14(new BigDecimal("-0.0000136986301369863")))
                .isEqualByComparingTo("-0.00001369863013");
    }

    @Test
    @DisplayName("trunc5 stores five decimals toward zero")
    void truncatesStoredAccrual() {
        assertThat(Precision.trunc5(new BigDecimal("172.602739719"))).isEqualByComparingTo("172.60273");
        assertThat(Precision.trunc5(new BigDecimal("-1.369863013"))).isEqualByComparingTo("-1.36986");
        assertThat(Precision.trunc5(new BigDecimal("10.958909999"))).isEqualByComparingTo("10.95890");
    }

    @Test
    @DisplayName("round2 presents currency cents half-up")
    void roundsPresentation() {
        assertThat(Precision.round2(new BigDecimal("172.60273"))).isEqualByComparingTo("172.60");
        assertThat(Precision.round2(new BigDecimal("134.246575335"))).isEqualByComparingTo("134.25");
        assertThat(Precision.round2(new BigDecimal("2.675"))).isEqualByComparingTo("2.68");
        assertThat(Precision.round2(new BigDecimal("1.36986"))).isEqualByComparingTo("1.37");
    }

    @Test
    @DisplayName("extended division keeps enough digits for 14-decimal factors")
    void dividesWithExtendedPrecision() {
        assertThat(Precision.plain(Precision.divide(BigDecimal.ONE, new BigDecimal("3")), 14))
                .isEqualTo("0.33333333333333");
    }
}
