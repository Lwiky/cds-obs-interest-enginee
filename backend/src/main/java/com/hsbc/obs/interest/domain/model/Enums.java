package com.hsbc.obs.interest.domain.model;

/** Domain enumerations from the FRD. Nested to keep the model compact. */
public final class Enums {

    private Enums() {
    }

    public enum CalcMode {
        SIMPLE, COMPOUND
    }

    public enum TierMethod {
        STRAIGHT, MULTI_STEP
    }

    public enum DayOption {
        A, B, C, E
    }

    public enum InterestType {
        CREDIT, NCI
    }

    public enum PostingType {
        CAPITALIZE, NCI_CHARGE
    }

    public enum ReconStatus {
        BALANCED, ALARM
    }
}
