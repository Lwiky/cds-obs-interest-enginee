package com.hsbc.obs.interest.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/** FRD §4.1 MARKET_RATE_FIXING, identified by code plus fixing date. */
@Entity
@Table(name = "MARKET_RATE_FIXING")
public class FixingEntity {

    @Id
    @Column(name = "FIXING_ID", length = 60)
    public String fixingId;

    @Column(name = "RATE_CODE", length = 30, nullable = false)
    public String rateCode;

    @Column(name = "FIXING_DATE", nullable = false)
    public LocalDate fixingDate;

    @Column(name = "TENOR", length = 10)
    public String tenor;

    @Column(name = "BID_RATE", precision = 18, scale = 10)
    public BigDecimal bidRate;

    @Column(name = "OFFER_RATE", precision = 18, scale = 10)
    public BigDecimal offerRate;

    @Column(name = "APPLIED_RATE", precision = 18, scale = 10)
    public BigDecimal appliedRate;

    @Column(name = "STATUS", length = 10)
    public String status = "ACTIVE";

    @Column(name = "FALLBACK_RATE_CODE", length = 30)
    public String fallbackRateCode;
}
