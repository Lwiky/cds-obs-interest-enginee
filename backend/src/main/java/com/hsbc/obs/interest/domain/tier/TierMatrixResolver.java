package com.hsbc.obs.interest.domain.tier;

import com.hsbc.obs.interest.domain.model.TierCell;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** FR-03 two-dimensional lookup: TRB band selects the row, balance band the cell. */
public final class TierMatrixResolver {

    public TierCell locate(BigDecimal trb, BigDecimal balance, List<TierCell> cells) {
        List<TierCell> row = row(trb, cells);
        return row.stream()
                .filter(cell -> cell.balanceWithin(balance))
                .findFirst()
                .orElseThrow(() -> SchemeValidationException.noTierForBalance(
                        "no balance band for " + balance + " in TRB row " + trb));
    }

    public List<TierCell> row(BigDecimal trb, List<TierCell> cells) {
        List<TierCell> row = cells.stream()
                .filter(cell -> cell.trbWithin(trb))
                .sorted(Comparator.comparing(TierCell::bandLower))
                .toList();
        if (row.isEmpty()) {
            throw SchemeValidationException.noTierForBalance("no TRB band for " + trb);
        }
        return row;
    }

    /** Active bands in ascending order, clipped to the balance so no empty slices are produced. */
    public List<TierCell> activeBands(BigDecimal trb, BigDecimal balance, List<TierCell> cells) {
        List<TierCell> active = new ArrayList<>();
        for (TierCell cell : row(trb, cells)) {
            if (cell.bandLower().compareTo(balance) < 0) {
                active.add(cell);
            }
        }
        if (active.isEmpty()) {
            active.add(row(trb, cells).getFirst());
        }
        return active;
    }

    /** Groups cells by TRB row, preserving declaration order of rows. */
    public Map<String, List<TierCell>> rows(List<TierCell> cells) {
        Map<String, List<TierCell>> rows = new LinkedHashMap<>();
        for (TierCell cell : cells) {
            rows.computeIfAbsent(cell.trbKey(), k -> new ArrayList<>()).add(cell);
        }
        return rows;
    }
}
