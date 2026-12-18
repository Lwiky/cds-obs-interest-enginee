package com.hsbc.obs.interest.domain.pricing;

import com.hsbc.obs.interest.domain.model.PricingResult;
import com.hsbc.obs.interest.domain.model.SchemeSpec;
import com.hsbc.obs.interest.domain.model.TierCell;
import com.hsbc.obs.interest.domain.precision.Precision;
import com.hsbc.obs.interest.domain.tier.SchemeValidationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * FR-02 four-layer rate composition, fixed order (D12):
 * source fixing → base margin → tier variance/spread → floor/cap clamp.
 */
public final class RateCompositionService {

    private static final String ABSOLUTE_PREFIX = "ABS:";

    private record ResolvedSource(BigDecimal rate, boolean fallbackApplied, String code) {
    }

    public PricingResult compose(SchemeSpec scheme, TierCell cell, LocalDate date, FixingProvider fixings) {
        String sourceCode = cell.sourceRateCode() != null && !cell.sourceRateCode().isBlank()
                ? cell.sourceRateCode()
                : scheme.baseRateCode();

        ResolvedSource source = resolveSource(sourceCode, date, fixings, scheme.fallbackRateCode());

        BigDecimal one = BigDecimal.ONE;
        BigDecimal baseRate = source.rate()
                .multiply(one.add(scheme.marginPct()), Precision.EXTENDED)
                .add(scheme.marginAdditive(), Precision.EXTENDED);

        BigDecimal derived = baseRate
                .multiply(one.add(cell.pctVariance()), Precision.EXTENDED)
                .add(cell.baseSpread(), Precision.EXTENDED)
                .add(cell.bonusSpread(), Precision.EXTENDED);

        BigDecimal floor = cell.minRate() != null ? cell.minRate() : scheme.minRate();
        BigDecimal cap = cell.maxRate() != null ? cell.maxRate() : scheme.maxRate();

        if (floor != null && cap != null && floor.compareTo(cap) > 0) {
            throw SchemeValidationException.floorAboveCap(
                    "floor " + floor + " greater than cap " + cap + " on scheme " + scheme.schemeId());
        }

        BigDecimal applied = derived;
        boolean clamped = false;
        if (floor != null && applied.compareTo(floor) < 0) {
            applied = floor;
            clamped = true;
        }
        if (cap != null && applied.compareTo(cap) > 0) {
            applied = cap;
            clamped = true;
        }

        return new PricingResult(source.code(), source.rate(), scheme.marginPct(), scheme.marginAdditive(),
                baseRate, cell.pctVariance(), cell.baseSpread(), cell.bonusSpread(), derived,
                floor, cap, applied, clamped, source.fallbackApplied());
    }

    private ResolvedSource resolveSource(String code, LocalDate date, FixingProvider fixings, String fallbackCode) {
        if (code == null || code.isBlank()) {
            throw SchemeValidationException.missingFixing("scheme has no base rate code for " + date);
        }
        if (code.startsWith(ABSOLUTE_PREFIX)) {
            return new ResolvedSource(new BigDecimal(code.substring(ABSOLUTE_PREFIX.length())), false, code);
        }

        Optional<Fixing> fixing = fixings.find(code, date);
        if (fixing.isPresent()) {
            return new ResolvedSource(fixing.get().appliedRate(), false, code);
        }

        if (fallbackCode != null && !fallbackCode.isBlank()) {
            Optional<Fixing> fallback = fixings.find(fallbackCode, date);
            if (fallback.isPresent()) {
                return new ResolvedSource(fallback.get().appliedRate(), true, fallbackCode);
            }
        }
        throw SchemeValidationException.missingFixing("no fixing for " + code + " on " + date);
    }
}
