package com.hsbc.obs.interest.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** FRD §4.1 INTEREST_TIER_MATRIX. */
@Entity
@Table(name = "INTEREST_TIER_MATRIX")
public class TierCellEntity {

    @Id
    @Column(name = "TIER_ID", length = 60)
    public String tierId;

    @Column(name = "SCHEME_ID", length = 40, nullable = false)
    public String schemeId;

    @Column(name = "TIER_INDEX")
    public Integer tierIndex;

    @Column(name = "TRB_LOWER", precision = 18, scale = 2)
    public BigDecimal trbLower = BigDecimal.ZERO;

    @Column(name = "TRB_UPPER", precision = 18, scale = 2)
    public BigDecimal trbUpper;

    @Column(name = "BAL_LOWER", precision = 18, scale = 2)
    public BigDecimal balLower = BigDecimal.ZERO;

    @Column(name = "BAL_UPPER", precision = 18, scale = 2)
    public BigDecimal balUpper;

    @Column(name = "SOURCE_RATE_CODE", length = 30)
    public String sourceRateCode;

    @Column(name = "BASE_SPREAD", precision = 9, scale = 6)
    public BigDecimal baseSpread = BigDecimal.ZERO;

    @Column(name = "PCT_VARIANCE", precision = 7, scale = 4)
    public BigDecimal pctVariance = BigDecimal.ZERO;

    @Column(name = "BONUS_SPREAD", precision = 9, scale = 6)
    public BigDecimal bonusSpread = BigDecimal.ZERO;

    @Column(name = "MIN_RATE", precision = 18, scale = 10)
    public BigDecimal minRate;

    @Column(name = "MAX_RATE", precision = 18, scale = 10)
    public BigDecimal maxRate;
}
