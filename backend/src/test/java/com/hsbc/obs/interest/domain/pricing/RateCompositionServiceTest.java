package com.hsbc.obs.interest.domain.pricing;

import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.model.PricingResult;
import com.hsbc.obs.interest.domain.model.SchemeSpec;
import com.hsbc.obs.interest.domain.model.TierCell;
import com.hsbc.obs.interest.domain.tier.SchemeValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** FR-02: four-layer composition, clamping, fallback and missing fixing. */
class RateCompositionServiceTest {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final LocalDate DATE = LocalDate.of(2026, 3, 2);

    private final RateCompositionService service = new RateCompositionService();

    private static TierCell cell(String spread, String floor, String cap) {
        return new TierCell(1, ZERO, null, ZERO, null, null, new BigDecimal(spread), ZERO, ZERO,
                floor == null ? null : new BigDecimal(floor),
                cap == null ? null : new BigDecimal(cap));
    }

    private static SchemeSpec scheme(String base, String marginPct, String fallback, TierCell cell) {
        return new SchemeSpec("S", "test", Enums.CalcMode.SIMPLE, Enums.TierMethod.STRAIGHT,
                Enums.DayOption.B, base, new BigDecimal(marginPct), ZERO, null, null, fallback,
                List.of(cell));
    }

    @Test
    @DisplayName("TC-009 four layers: source, margin, spread, floor clamp")
    void composesFourLayers() {
        SchemeSpec scheme = scheme("USDTD2", "-0.1", null, cell("-0.0017", "0.00001", "0.001"));
        MapFixingProvider fixings = MapFixingProvider.create()
                .putDefault("USDTD2", new BigDecimal("0.000819"));

        PricingResult result = service.compose(scheme, scheme.cells().getFirst(), DATE, fixings);

        assertThat(result.sourceRate()).isEqualByComparingTo("0.000819");
        assertThat(result.baseRate()).isEqualByComparingTo("0.0007371");
        assertThat(result.derivedRate()).isEqualByComparingTo("-0.0009629");
        assertThat(result.appliedRate()).isEqualByComparingTo("0.00001");
        assertThat(result.clamped()).isTrue();
    }

    @Test
    @DisplayName("cap clamps a combined spread")
    void clampsToCap() {
        SchemeSpec scheme = scheme("ABS:0.0475", "0", null, cell("0.015", null, "0.06"));

        PricingResult result = service.compose(scheme, scheme.cells().getFirst(), DATE,
                MapFixingProvider.create());

        assertThat(result.derivedRate()).isEqualByComparingTo("0.0625");
        assertThat(result.appliedRate()).isEqualByComparingTo("0.06");
        assertThat(result.clamped()).isTrue();
    }

    @Test
    @DisplayName("missing fixing without fallback raises MISSING_FIXING")
    void missingFixingFails() {
        SchemeSpec scheme = scheme("USDTD2", "0", null, cell("0", null, null));

        assertThatThrownBy(() -> service.compose(scheme, scheme.cells().getFirst(), DATE,
                MapFixingProvider.create()))
                .isInstanceOf(SchemeValidationException.class)
                .hasMessageContaining("MISSING_FIXING");
    }

    @Test
    @DisplayName("configured fallback is applied and flagged")
    void appliesFallback() {
        SchemeSpec scheme = scheme("USDTD2", "0", "USDTDR", cell("0", null, null));
        MapFixingProvider fixings = MapFixingProvider.create()
                .putDefault("USDTDR", new BigDecimal("0.00001"));

        PricingResult result = service.compose(scheme, scheme.cells().getFirst(), DATE, fixings);

        assertThat(result.appliedRate()).isEqualByComparingTo("0.00001");
        assertThat(result.fallbackApplied()).isTrue();
        assertThat(result.sourceRateCode()).isEqualTo("USDTDR");
    }

    @Test
    @DisplayName("cell source code overrides the scheme base code (tier override)")
    void cellSourceOverride() {
        TierCell override = new TierCell(2, ZERO, null, new BigDecimal("500000"), null, "AUDTD2",
                new BigDecimal("-0.025"), ZERO, ZERO, ZERO, null);
        SchemeSpec scheme = new SchemeSpec("S", "test", Enums.CalcMode.SIMPLE,
                Enums.TierMethod.STRAIGHT, Enums.DayOption.C, "ONAUBD", ZERO, ZERO, ZERO, null, null,
                List.of(override));
        MapFixingProvider fixings = MapFixingProvider.create()
                .putDefault("ONAUBD", new BigDecimal("0.02575"))
                .putDefault("AUDTD2", new BigDecimal("0.025034"));

        PricingResult result = service.compose(scheme, override, DATE, fixings);

        assertThat(result.sourceRateCode()).isEqualTo("AUDTD2");
        assertThat(result.appliedRate()).isEqualByComparingTo("0.000034");
    }
}
