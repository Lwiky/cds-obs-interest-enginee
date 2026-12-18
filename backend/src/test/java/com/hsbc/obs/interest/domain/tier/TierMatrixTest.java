package com.hsbc.obs.interest.domain.tier;

import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.model.SchemeSpec;
import com.hsbc.obs.interest.domain.model.TierCell;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** FR-03/FR-04: lookup, boundary inclusivity and deployment validation. */
class TierMatrixTest {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private static TierCell band(int i, String lo, String hi) {
        return new TierCell(i, ZERO, null, new BigDecimal(lo),
                hi == null ? null : new BigDecimal(hi), null, ZERO, ZERO, ZERO, ZERO, null);
    }

    private static SchemeSpec scheme(List<TierCell> cells) {
        return new SchemeSpec("S", "test", Enums.CalcMode.SIMPLE, Enums.TierMethod.MULTI_STEP,
                Enums.DayOption.C, "ABS:0.0", ZERO, ZERO, null, null, null, cells);
    }

    @Test
    @DisplayName("boundary values fall into the closed cent interval")
    void boundaryInclusivity() {
        TierMatrixResolver resolver = new TierMatrixResolver();
        List<TierCell> cells = List.of(band(1, "0", "99999.99"), band(2, "100000", null));

        assertThat(resolver.locate(ZERO, new BigDecimal("99999.99"), cells).index()).isEqualTo(1);
        assertThat(resolver.locate(ZERO, new BigDecimal("100000.00"), cells).index()).isEqualTo(2);
    }

    @Test
    @DisplayName("multi-step slices price each band separately")
    void slicesBalanceAcrossBands() {
        List<TierCell> cells = List.of(band(1, "0", "99999.99"),
                band(2, "100000", "299999.99"), band(3, "300000", null));

        var slices = new TierSlicer().slice(cells, new BigDecimal("450000.00"));

        assertThat(slices).hasSize(3);
        assertThat(slices.get(0).balance()).isEqualByComparingTo("100000.00");
        assertThat(slices.get(1).balance()).isEqualByComparingTo("200000.00");
        assertThat(slices.get(2).balance()).isEqualByComparingTo("150000.00");
        assertThat(slices.stream().map(TierSlicer.Slice::balance).reduce(ZERO, BigDecimal::add))
                .isEqualByComparingTo("450000.00");
    }

    @Test
    @DisplayName("a cent gap is rejected with TIER_GAP")
    void detectsGap() {
        SchemeSpec invalid = scheme(List.of(band(1, "0", "4999.99"), band(2, "5001.00", null)));

        SchemeValidator.Report report = new SchemeValidator().validate(invalid);

        assertThat(report.valid()).isFalse();
        assertThat(report.issues()).extracting(SchemeValidator.Issue::code).contains("TIER_GAP");
        assertThatThrownBy(() -> new SchemeValidator().requireValid(invalid))
                .isInstanceOf(SchemeValidationException.class)
                .hasMessageContaining("TIER_GAP");
    }

    @Test
    @DisplayName("an overlap is rejected with TIER_OVERLAP")
    void detectsOverlap() {
        SchemeSpec invalid = scheme(List.of(band(1, "0", "5000.00"), band(2, "5000.00", null)));

        assertThat(new SchemeValidator().validate(invalid).issues())
                .extracting(SchemeValidator.Issue::code).contains("TIER_OVERLAP");
    }

    @Test
    @DisplayName("floor above cap is rejected with FLOOR_GT_CAP")
    void rejectsInvertedBounds() {
        SchemeSpec invalid = new SchemeSpec("S", "bad", Enums.CalcMode.SIMPLE, Enums.TierMethod.STRAIGHT,
                Enums.DayOption.C, "ABS:0.01", ZERO, ZERO, new BigDecimal("0.02"),
                new BigDecimal("0.01"), null, List.of(band(1, "0", null)));

        assertThat(new SchemeValidator().validate(invalid).issues())
                .extracting(SchemeValidator.Issue::code).contains("FLOOR_GT_CAP");
    }

    @Test
    @DisplayName("a valid closed matrix passes")
    void acceptsValidMatrix() {
        SchemeSpec valid = scheme(List.of(band(1, "0", "99999.99"),
                band(2, "100000", "299999.99"), band(3, "300000", null)));

        assertThat(new SchemeValidator().validate(valid).valid()).isTrue();
    }
}
