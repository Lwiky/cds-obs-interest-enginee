package com.hsbc.obs.interest.service;

import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.precision.Precision;
import com.hsbc.obs.interest.persistence.AccrualRepository;
import com.hsbc.obs.interest.persistence.AdjustmentRepository;
import com.hsbc.obs.interest.persistence.PostingRepository;
import com.hsbc.obs.interest.persistence.ReconciliationRepository;
import com.hsbc.obs.interest.persistence.entity.PostingEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** FR-10: period capitalization with a single idempotent posting instruction. */
@Service
@Transactional
public class CapitalizationService {

    private final AccrualRepository accruals;
    private final AdjustmentRepository adjustments;
    private final PostingRepository postings;
    private final ReconciliationRepository reconciliations;
    private final ReconciliationService reconciliationService;
    private final LedgerService ledger;
    private final AuditService audit;

    public CapitalizationService(AccrualRepository accruals, AdjustmentRepository adjustments,
                                 PostingRepository postings, ReconciliationRepository reconciliations,
                                 ReconciliationService reconciliationService, LedgerService ledger,
                                 AuditService audit) {
        this.accruals = accruals;
        this.adjustments = adjustments;
        this.postings = postings;
        this.reconciliations = reconciliations;
        this.reconciliationService = reconciliationService;
        this.ledger = ledger;
        this.audit = audit;
    }

    public record Outcome(PostingEntity instruction, BigDecimal opening, BigDecimal accruedInPeriod,
                          BigDecimal adjustmentsInPeriod, BigDecimal capitalizedAmount,
                          BigDecimal closingPosition, boolean duplicateSuppressed,
                          ReconciliationService.Proof proof) {
    }

    @Transactional(readOnly = true)
    public java.util.List<PostingEntity> instructions(String accountId) {
        return accountId == null || accountId.isBlank()
                ? postings.findAllByOrderByCreatedAtDesc()
                : postings.findByAccountIdOrderByPeriodStartDesc(accountId);
    }

    public Outcome capitalize(String accountId, LocalDate periodStart, LocalDate periodEnd,
                              LocalDate postingDate, String operator) {
        String key = Idempotency.key(accountId, periodStart, periodEnd, "CAPITALIZE");
        Optional<PostingEntity> existing = postings.findByIdempotencyKey(key);

        if (existing.isPresent()) {
            PostingEntity instruction = existing.get();
            BigDecimal closing = ledger.position(accountId);
            ReconciliationService.Proof proof = reconciliationService.prove(
                    BigDecimal.ZERO, accruals.sumAll(accountId), adjustments.sumAll(accountId),
                    postings.sumByAccountAndType(accountId, Enums.PostingType.CAPITALIZE.name()), closing);
            audit.record(operator, "CAPITALIZATION_DUPLICATE_SUPPRESSED", "POSTING",
                    instruction.instructionId, "key " + key);
            return new Outcome(instruction, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    instruction.totalInterest, closing, true, proof);
        }

        BigDecimal opening = openingBefore(accountId, periodStart);
        BigDecimal accrued = accruals.sumBetween(accountId, periodStart, periodEnd);
        BigDecimal adjusted = adjustments.sumBetween(accountId, periodStart, periodEnd);
        BigDecimal capitalized = Precision.trunc5(opening.add(accrued).add(adjusted));

        PostingEntity instruction = new PostingEntity();
        instruction.instructionId = UUID.randomUUID().toString();
        instruction.accountId = accountId;
        instruction.periodStart = periodStart;
        instruction.periodEnd = periodEnd;
        instruction.totalInterest = Precision.round2(capitalized);
        instruction.postingType = Enums.PostingType.CAPITALIZE.name();
        instruction.idempotencyKey = key;
        instruction.status = "POSTED";
        PostingEntity saved = postings.save(instruction);

        BigDecimal closing = ledger.position(accountId);
        ReconciliationService.Proof proof = reconciliationService.prove(
                opening, accrued, adjusted, capitalized, closing);
        ledger.persistProof(accountId, periodEnd, proof);

        audit.record(operator, "PERIOD_CAPITALIZATION", "POSTING", saved.instructionId,
                "period " + periodStart + " to " + periodEnd + " total " + saved.totalInterest.toPlainString());

        return new Outcome(saved, opening, accrued, adjusted, capitalized, closing, false, proof);
    }

    private BigDecimal openingBefore(String accountId, LocalDate periodStart) {
        BigDecimal accruedBefore = accruals.sumBefore(accountId, periodStart);
        BigDecimal adjustedBefore = adjustments.sumBefore(accountId, periodStart);
        BigDecimal capitalizedBefore = postings
                .findByAccountIdAndPostingTypeAndPeriodEndLessThan(accountId,
                        Enums.PostingType.CAPITALIZE.name(), periodStart)
                .stream()
                .map(posting -> posting.totalInterest)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return Precision.trunc5(accruedBefore.add(adjustedBefore).subtract(capitalizedBefore));
    }
}
