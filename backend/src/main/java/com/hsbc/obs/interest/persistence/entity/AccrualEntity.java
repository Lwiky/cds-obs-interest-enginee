package com.hsbc.obs.interest.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** FRD §4.1 DAILY_ACCRUAL_LEDGER: one immutable row per account, date and interest type. */
@Entity
@Table(name = "DAILY_ACCRUAL_LEDGER",
        uniqueConstraints = @UniqueConstraint(name = "UK_ACCRUAL",
                columnNames = {"ACCOUNT_ID", "ACCRUAL_DATE", "INTEREST_TYPE"}),
        indexes = @Index(name = "IX_ACCRUAL_ACCOUNT", columnList = "ACCOUNT_ID,ACCRUAL_DATE"))
public class AccrualEntity {

    @Id
    @Column(name = "ACCRUAL_ID", length = 40)
    public String accrualId;

    @Column(name = "ACCOUNT_ID", length = 40, nullable = false)
    public String accountId;

    @Column(name = "CURRENCY", length = 3)
    public String currency;

    @Column(name = "SCHEME_ID", length = 40)
    public String schemeId;

    @Column(name = "ACCRUAL_DATE", nullable = false)
    public LocalDate accrualDate;

    @Column(name = "DAY_END_BALANCE", precision = 18, scale = 2)
    public BigDecimal dayEndBalance;

    @Column(name = "APPLIED_RATE", precision = 18, scale = 10)
    public BigDecimal appliedRate;

    @Column(name = "DAILY_FACTOR", precision = 18, scale = 14)
    public BigDecimal dailyFactor;

    @Column(name = "ACCRUED_AMOUNT", precision = 18, scale = 5)
    public BigDecimal accruedAmount;

    @Column(name = "INTEREST_TYPE", length = 10)
    public String interestType;

    @Column(name = "STATUS", length = 12)
    public String status = "POSTED";

    @Column(name = "CREATED_AT")
    public Instant createdAt = Instant.now();
}
