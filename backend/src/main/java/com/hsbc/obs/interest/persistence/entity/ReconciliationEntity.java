package com.hsbc.obs.interest.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Daily roll-forward proof (FR-10). */
@Entity
@Table(name = "ACCRUAL_RECONCILIATION")
public class ReconciliationEntity {

    @Id
    @Column(name = "RECON_ID", length = 40)
    public String reconId;

    @Column(name = "ACCOUNT_ID", length = 40, nullable = false)
    public String accountId;

    @Column(name = "BUSINESS_DATE", nullable = false)
    public LocalDate businessDate;

    @Column(name = "OPENING_ACCRUAL", precision = 18, scale = 5)
    public BigDecimal opening;

    @Column(name = "DAILY_ACCRUALS", precision = 18, scale = 5)
    public BigDecimal accruals;

    @Column(name = "ADJUSTMENTS", precision = 18, scale = 5)
    public BigDecimal adjustments;

    @Column(name = "CAPITALIZED_AMOUNT", precision = 18, scale = 5)
    public BigDecimal capitalized;

    @Column(name = "CLOSING_ACCRUAL", precision = 18, scale = 5)
    public BigDecimal closing;

    @Column(name = "RESIDUAL", precision = 18, scale = 5)
    public BigDecimal residual;

    @Column(name = "STATUS", length = 12)
    public String status;

    @Column(name = "CREATED_AT")
    public Instant createdAt = Instant.now();
}
