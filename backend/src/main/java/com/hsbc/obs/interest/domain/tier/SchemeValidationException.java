package com.hsbc.obs.interest.domain.tier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Raised when a tier matrix or scheme cannot be used/compiled (FRD error framework). */
public class SchemeValidationException extends RuntimeException {

    private final String code;

    public SchemeValidationException(String code, String message) {
        super(code + ": " + message);
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static SchemeValidationException tierGap(String detail) {
        return new SchemeValidationException("TIER_GAP", detail);
    }

    public static SchemeValidationException tierOverlap(String detail) {
        return new SchemeValidationException("TIER_OVERLAP", detail);
    }

    public static SchemeValidationException floorAboveCap(String detail) {
        return new SchemeValidationException("FLOOR_GT_CAP", detail);
    }

    public static SchemeValidationException noTierForBalance(String detail) {
        return new SchemeValidationException("TIER_GAP", detail);
    }

    public static SchemeValidationException missingFixing(String detail) {
        return new SchemeValidationException("MISSING_FIXING", detail);
    }

    public static List<SchemeValidationException> empty() {
        return new ArrayList<>();
    }

    public static Comparator<com.hsbc.obs.interest.domain.model.TierCell> byBalanceBand() {
        return Comparator.comparing(com.hsbc.obs.interest.domain.model.TierCell::bandLower);
    }
}
