package com.hsbc.obs.interest.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** FRD §4.1 INTEREST_ADJUSTMENT_LOG: immutable delta journal. */
@Entity
@Table(name = "INTEREST_ADJUSTMENT_LOG")
public class AdjustmentEntity {

    @Id
    @Column(name = "ADJUSTMENT_ID", length = 40)
    public String adjustmentId;

    @Column(name = "ACCOUNT_ID", length = 40, nullable = false)
    public String accountId;

    @Column(name = "VALUE_DATE", nullable = false)
    public LocalDate valueDate;

    @Column(name = "POSTING_DATE", nullable = false)
    public LocalDate postingDate;

    @Column(name = "ORIGINAL_ACCRUAL", precision = 18, scale = 5)
    public BigDecimal originalAccrual;

    @Column(name = "REVISED_ACCRUAL", precision = 18, scale = 5)
    public BigDecimal revisedAccrual;

    @Column(name = "DELTA_AMOUNT", precision = 18, scale = 5)
    public BigDecimal deltaAmount;

    @Column(name = "IDEMPOTENCY_KEY", length = 64, nullable = false, unique = true)
    public String idempotencyKey;

    @Column(name = "REASON_CODE", length = 30)
    public String reasonCode;

    @Column(name = "CREATED_AT")
    public Instant createdAt = Instant.now();
}
