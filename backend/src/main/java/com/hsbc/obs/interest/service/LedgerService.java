package com.hsbc.obs.interest.service;

import com.hsbc.obs.interest.domain.model.CalcRequest;
import com.hsbc.obs.interest.domain.model.CalculationResult;
import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.precision.Precision;
import com.hsbc.obs.interest.persistence.AccrualRepository;
import com.hsbc.obs.interest.persistence.AdjustmentRepository;
import com.hsbc.obs.interest.persistence.PostingRepository;
import com.hsbc.obs.interest.persistence.ReconciliationRepository;
import com.hsbc.obs.interest.persistence.entity.AccrualEntity;
import com.hsbc.obs.interest.persistence.entity.ReconciliationEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** FR-10: accrual ledger position, persistence and roll-forward proof. */
@Service
@Transactional
public class LedgerService {

    private final AccrualRepository accruals;
    private final AdjustmentRepository adjustments;
    private final PostingRepository postings;
    private final ReconciliationRepository reconciliations;
    private final ReconciliationService reconciliationService;

    public LedgerService(AccrualRepository accruals, AdjustmentRepository adjustments,
                         PostingRepository postings, ReconciliationRepository reconciliations,
                         ReconciliationService reconciliationService) {
        this.accruals = accruals;
        this.adjustments = adjustments;
        this.postings = postings;
        this.reconciliations = reconciliations;
        this.reconciliationService = reconciliationService;
    }

    public record LedgerView(String accountId, String currency, BigDecimal position,
                             BigDecimal openingPosition, List<AccrualEntity> accruals,
                             List<com.hsbc.obs.interest.persistence.entity.AdjustmentEntity> adjustments,
                             List<com.hsbc.obs.interest.persistence.entity.PostingEntity> postings,
                             ReconciliationService.Proof reconciliation) {
    }

    public BigDecimal position(String accountId) {
        BigDecimal credited = accruals.sumAll(accountId);
        BigDecimal adjusted = adjustments.sumAll(accountId);
        BigDecimal capitalized = postings.sumByAccountAndType(accountId, Enums.PostingType.CAPITALIZE.name());
        return Precision.trunc5(credited.add(adjusted).subtract(capitalized));
    }

    /** Position before any capitalisation payout: all accruals plus all adjustment deltas. */
    public BigDecimal openingPosition(String accountId) {
        return Precision.trunc5(accruals.sumAll(accountId).add(adjustments.sumAll(accountId)));
    }

    public AccrualEntity recordEod(CalcRequest request, CalculationResult result) {
        String type = result.interestType().name();
        AccrualEntity entity = accruals
                .findByAccountIdAndAccrualDateAndInterestType(request.accountId(),
                        request.calculationDate(), type)
                .orElseGet(() -> {
                    AccrualEntity created = new AccrualEntity();
                    created.accrualId = UUID.randomUUID().toString();
                    created.accountId = request.accountId();
                    created.accrualDate = request.calculationDate();
                    created.interestType = type;
                    return created;
                });

        entity.currency = request.currency();
        entity.schemeId = result.resolvedSchemeId();
        entity.dayEndBalance = request.dayEndLedgerBalance();
        entity.appliedRate = result.appliedRate();
        entity.dailyFactor = new BigDecimal(result.dailyRateFactor());
        entity.accruedAmount = result.dailyAccrualStored();
        entity.status = result.exceptionCode() == null ? "POSTED" : "ROUTED";
        AccrualEntity saved = accruals.save(entity);

        BigDecimal opening = accruals.sumBefore(request.accountId(), request.calculationDate());
        BigDecimal closing = opening.add(result.dailyAccrualStored());
        ReconciliationService.Proof proof = reconciliationService.prove(
                opening, result.dailyAccrualStored(), BigDecimal.ZERO, BigDecimal.ZERO, closing);
        persistProof(request.accountId(), request.calculationDate(), proof);
        return saved;
    }

    public ReconciliationEntity persistProof(String accountId, LocalDate businessDate,
                                             ReconciliationService.Proof proof) {
        ReconciliationEntity entity = reconciliations
                .findFirstByAccountIdAndBusinessDate(accountId, businessDate)
                .orElseGet(ReconciliationEntity::new);
        entity.reconId = accountId + "|" + businessDate;
        entity.accountId = accountId;
        entity.businessDate = businessDate;
        entity.opening = proof.opening();
        entity.accruals = proof.accruals();
        entity.adjustments = proof.adjustments();
        entity.capitalized = proof.capitalized();
        entity.closing = proof.closing();
        entity.residual = proof.residual();
        entity.status = proof.status().name();
        return reconciliations.save(entity);
    }

    @Transactional(readOnly = true)
    public LedgerView view(String accountId) {
        List<AccrualEntity> accrualRows = accruals.findByAccountIdOrderByAccrualDateAsc(accountId);
        var adjustmentRows = adjustments.findByAccountIdOrderByPostingDateAsc(accountId);
        var postingRows = postings.findByAccountIdOrderByPeriodStartDesc(accountId);

        var proofEntity = reconciliations.findFirstByAccountIdOrderByBusinessDateDesc(accountId).orElse(null);
        ReconciliationService.Proof proof = proofEntity != null
                ? new ReconciliationService.Proof(proofEntity.opening, proofEntity.accruals,
                        proofEntity.adjustments, proofEntity.capitalized, proofEntity.closing,
                        proofEntity.residual, Enums.ReconStatus.valueOf(proofEntity.status),
                        ReconciliationService.TOLERANCE)
                : reconcileNow(accountId, accrualRows, adjustmentRows);

        String currency = accrualRows.isEmpty() ? null : accrualRows.getLast().currency;
        return new LedgerView(accountId, currency, position(accountId), openingPosition(accountId),
                accrualRows, adjustmentRows, postingRows, proof);
    }

    private ReconciliationService.Proof reconcileNow(String accountId,
                                                     List<AccrualEntity> accrualRows,
                                                     List<com.hsbc.obs.interest.persistence.entity.AdjustmentEntity> adjustmentRows) {
        BigDecimal accrued = accrualRows.stream().map(a -> a.accruedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal adjusted = adjustmentRows.stream().map(a -> a.deltaAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal capitalized = postings.sumByAccountAndType(accountId, Enums.PostingType.CAPITALIZE.name());
        BigDecimal closing = accrued.add(adjusted).subtract(capitalized);
        return reconciliationService.prove(BigDecimal.ZERO, accrued, adjusted, capitalized, closing);
    }
}
