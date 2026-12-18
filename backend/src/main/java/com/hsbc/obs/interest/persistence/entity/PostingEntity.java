package com.hsbc.obs.interest.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** FRD §4.1 INTEREST_POSTING_INSTRUCTION: idempotent payout / fee instruction. */
@Entity
@Table(name = "INTEREST_POSTING_INSTRUCTION")
public class PostingEntity {

    @Id
    @Column(name = "INSTRUCTION_ID", length = 40)
    public String instructionId;

    @Column(name = "ACCOUNT_ID", length = 40, nullable = false)
    public String accountId;

    @Column(name = "PERIOD_START", nullable = false)
    public LocalDate periodStart;

    @Column(name = "PERIOD_END", nullable = false)
    public LocalDate periodEnd;

    @Column(name = "TOTAL_INTEREST", precision = 18, scale = 2)
    public BigDecimal totalInterest;

    @Column(name = "POSTING_TYPE", length = 12)
    public String postingType;

    @Column(name = "IDEMPOTENCY_KEY", length = 64, nullable = false, unique = true)
    public String idempotencyKey;

    @Column(name = "STATUS", length = 12)
    public String status = "POSTED";

    @Column(name = "CREATED_AT")
    public Instant createdAt = Instant.now();
}
