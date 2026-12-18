package com.hsbc.obs.interest.domain.tier;

import com.hsbc.obs.interest.domain.model.TierCell;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** FR-04 multi-step slicing: each band prices only the portion of balance inside it. */
public final class TierSlicer {

    public record Slice(TierCell cell, BigDecimal balance) {
    }

    public List<Slice> slice(List<TierCell> bands, BigDecimal basis) {
        List<TierCell> ordered = bands.stream()
                .sorted(Comparator.comparing(TierCell::bandLower))
                .toList();
        List<Slice> slices = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            TierCell cell = ordered.get(i);
            // Bands are contiguous: the next band's lower bound is this band's exclusive upper.
            // The 0.01 shown between published bounds is a display convention, not a gap in money.
            BigDecimal upperExclusive = i + 1 < ordered.size() ? ordered.get(i + 1).bandLower() : basis;
            BigDecimal top = basis.min(upperExclusive);
            BigDecimal slice = top.subtract(cell.bandLower());
            if (slice.signum() > 0) {
                slices.add(new Slice(cell, slice));
            }
        }
        return slices;
    }
}
