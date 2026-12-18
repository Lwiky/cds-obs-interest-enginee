package com.hsbc.obs.interest.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/** FRD §4.1 INTEREST_SCHEME_DEF. */
@Entity
@Table(name = "INTEREST_SCHEME_DEF")
public class SchemeEntity {

    @Id
    @Column(name = "SCHEME_ID", length = 40)
    public String schemeId;

    @Column(name = "VERSION_NO")
    public Integer versionNo = 1;

    @Column(name = "SCHEME_NAME", length = 80)
    public String schemeName;

    @Column(name = "CALC_MODE", length = 10, nullable = false)
    public String calcMode;

    @Column(name = "TIER_METHOD", length = 12, nullable = false)
    public String tierMethod;

    @Column(name = "DAY_OPTION", length = 1, nullable = false)
    public String dayOption;

    @Column(name = "BASE_RATE_CODE", length = 30)
    public String baseRateCode;

    @Column(name = "MARGIN_PCT", precision = 9, scale = 6)
    public BigDecimal marginPct = BigDecimal.ZERO;

    @Column(name = "MARGIN_ADDITIVE", precision = 9, scale = 6)
    public BigDecimal marginAdditive = BigDecimal.ZERO;

    @Column(name = "MIN_RATE", precision = 18, scale = 10)
    public BigDecimal minRate;

    @Column(name = "MAX_RATE", precision = 18, scale = 10)
    public BigDecimal maxRate;

    @Column(name = "FALLBACK_RATE_CODE", length = 30)
    public String fallbackRateCode;

    @Column(name = "EFFECTIVE_FROM")
    public LocalDate effectiveFrom;

    @Column(name = "EFFECTIVE_TO")
    public LocalDate effectiveTo;
}
