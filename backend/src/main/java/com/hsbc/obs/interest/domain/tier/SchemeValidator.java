package com.hsbc.obs.interest.domain.tier;

import com.hsbc.obs.interest.domain.model.SchemeSpec;
import com.hsbc.obs.interest.domain.model.TierCell;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Deployment-time validation (FR-03): bands must be closed cent intervals
 * {@code [lower, upper]} with {@code upper = nextLower - 0.01}, start at zero and
 * end open-ended. Floors must not exceed caps.
 */
public final class SchemeValidator {

    public record Issue(String code, String detail) {
    }

    public record Report(String schemeId, boolean valid, List<Issue> issues) {
    }

    public Report validate(SchemeSpec scheme) {
        List<Issue> issues = new ArrayList<>();

        if (scheme.minRate() != null && scheme.maxRate() != null
                && scheme.minRate().compareTo(scheme.maxRate()) > 0) {
            issues.add(new Issue("FLOOR_GT_CAP",
                    "scheme floor " + scheme.minRate() + " exceeds cap " + scheme.maxRate()));
        }

        Map<String, List<TierCell>> rows = new TierMatrixResolver().rows(scheme.cells());
        if (rows.isEmpty()) {
            issues.add(new Issue("TIER_GAP", "scheme has no tier cells"));
        }
        rows.forEach((rowKey, cells) -> validateRow(rowKey, cells, issues));

        return new Report(scheme.schemeId(), issues.isEmpty(), List.copyOf(issues));
    }

    public void requireValid(SchemeSpec scheme) {
        Report report = validate(scheme);
        if (!report.valid()) {
            Issue issue = report.issues().getFirst();
            throw new SchemeValidationException(issue.code(), issue.detail());
        }
    }

    private void validateRow(String rowKey, List<TierCell> cells, List<Issue> issues) {
        List<TierCell> sorted = cells.stream()
                .sorted(Comparator.comparing(TierCell::bandLower))
                .toList();

        if (sorted.getFirst().bandLower().compareTo(BigDecimal.ZERO) != 0) {
            issues.add(new Issue("TIER_GAP",
                    "row " + rowKey + " starts at " + sorted.getFirst().bandLower() + " instead of 0.00"));
        }

        for (int i = 0; i < sorted.size() - 1; i++) {
            TierCell current = sorted.get(i);
            TierCell next = sorted.get(i + 1);
            if (current.balUpper() == null) {
                issues.add(new Issue("TIER_OVERLAP",
                        "row " + rowKey + " band " + current.index() + " is open-ended before the last band"));
                continue;
            }
            BigDecimal expectedNextLower = current.balUpper().add(new BigDecimal("0.01"));
            int cmp = expectedNextLower.compareTo(next.bandLower());
            if (cmp < 0) {
                issues.add(new Issue("TIER_GAP", "row " + rowKey + " gap between "
                        + current.balUpper() + " and " + next.bandLower()));
            } else if (cmp > 0) {
                issues.add(new Issue("TIER_OVERLAP", "row " + rowKey + " overlap between "
                        + current.balUpper() + " and " + next.bandLower()));
            }

            BigDecimal floor = current.minRate() != null ? current.minRate() : null;
            BigDecimal cap = current.maxRate() != null ? current.maxRate() : null;
            if (floor != null && cap != null && floor.compareTo(cap) > 0) {
                issues.add(new Issue("FLOOR_GT_CAP",
                        "cell " + current.index() + " floor exceeds cap"));
            }
        }

        if (sorted.getLast().balUpper() != null) {
            issues.add(new Issue("TIER_GAP",
                    "row " + rowKey + " top band is closed at " + sorted.getLast().balUpper()));
        }
    }
}
