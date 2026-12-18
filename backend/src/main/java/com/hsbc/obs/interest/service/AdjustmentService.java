package com.hsbc.obs.interest.service;

import com.hsbc.obs.interest.domain.calc.InterestCalculator;
import com.hsbc.obs.interest.domain.calc.SchemeProvider;
import com.hsbc.obs.interest.domain.model.CalcRequest;
import com.hsbc.obs.interest.domain.model.CalculationResult;
import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.precision.Precision;
import com.hsbc.obs.interest.persistence.AccrualRepository;
import com.hsbc.obs.interest.persistence.AdjustmentRepository;
import com.hsbc.obs.interest.persistence.PostingRepository;
import com.hsbc.obs.interest.persistence.ReconciliationRepository;
import com.hsbc.obs.interest.persistence.entity.AccountProfileEntity;
import com.hsbc.obs.interest.persistence.entity.AccrualEntity;
import com.hsbc.obs.interest.persistence.entity.AdjustmentEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** FR-09: backdated replay producing an immutable delta adjustment with idempotency. */
@Service
@Transactional
public class AdjustmentService {

    private final InterestCalculator calculator;
    private final ConfigurationService configuration;
    private final AccrualRepository accruals;
    private final AdjustmentRepository adjustments;
    private final PostingRepository postings;
    private final ReconciliationRepository reconciliations;
    private final LedgerService ledger;
    private final AuditService audit;

    public AdjustmentService(InterestCalculator calculator, ConfigurationService configuration,
                             AccrualRepository accruals, AdjustmentRepository adjustments,
                             PostingRepository postings, ReconciliationRepository reconciliations,
                             LedgerService ledger, AuditService audit) {
        this.calculator = calculator;
        this.configuration = configuration;
        this.accruals = accruals;
        this.adjustments = adjustments;
        this.postings = postings;
        this.reconciliations = reconciliations;
        this.ledger = ledger;
        this.audit = audit;
    }

    public record Command(String accountId, LocalDate valueDate, LocalDate postingDate,
                          BigDecimal deltaBalance, String reasonCode, String idempotencyKey,
                          String schemeCode) {
    }

    public record Outcome(AdjustmentEntity adjustment, boolean duplicateSuppressed,
                          int replayedDays, String message) {
    }

    @Transactional(readOnly = true)
    public java.util.List<AdjustmentEntity> findAll() {
        return adjustments.findAllByOrderByPostingDateDesc();
    }

    @Transactional(readOnly = true)
    public java.util.List<AdjustmentEntity> findByAccount(String accountId) {
        return adjustments.findByAccountIdOrderByPostingDateAsc(accountId);
    }

    public Outcome post(Command command, String operator) {
        LocalDate postingDate = command.postingDate() != null
                ? command.postingDate() : command.valueDate().plusDays(3);
        String key = command.idempotencyKey() != null && !command.idempotencyKey().isBlank()
                ? command.idempotencyKey()
                : Idempotency.key(command.accountId(), command.valueDate(), postingDate,
                command.deltaBalance().toPlainString(), command.reasonCode());

        Optional<AdjustmentEntity> existing = adjustments.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            audit.record(operator, "ADJUSTMENT_DUPLICATE_SUPPRESSED", "ADJUSTMENT",
                    existing.get().adjustmentId, "key " + key);
            return new Outcome(existing.get(), true, 0, "duplicate suppressed");
        }

        AccountProfileEntity profile = configuration.profile(command.accountId()).orElse(null);
        String schemeId = command.schemeCode() != null && !command.schemeCode().isBlank()
                ? command.schemeCode()
                : profile != null ? profile.defaultSchemeId : "SCH-HKD-STD-01";
        String currency = profile != null ? profile.currency : "HKD";
        boolean staff = profile != null && profile.staff();
        boolean exempt = profile != null && profile.nciExempt();

        SchemeProvider provider = configuration.providerFor(command.accountId(), schemeId);

        BigDecimal originalBalance = accruals
                .findFirstByAccountIdOrderByAccrualDateDesc(command.accountId())
                .filter(row -> !row.accrualDate.isAfter(command.valueDate()))
                .map(row -> row.dayEndBalance)
                .orElse(BigDecimal.ZERO);

        BigDecimal revisedTotal = BigDecimal.ZERO;
        BigDecimal originalTotal = BigDecimal.ZERO;
        int days = 0;
        for (LocalDate day = command.valueDate(); day.isBefore(postingDate); day = day.plusDays(1)) {
            revisedTotal = revisedTotal.add(accrualFor(day, originalBalance.add(command.deltaBalance()),
                    currency, staff, exempt, schemeId, provider));
            originalTotal = originalTotal.add(accrualFor(day, originalBalance,
                    currency, staff, exempt, schemeId, provider));
            days++;
        }

        AdjustmentEntity entity = new AdjustmentEntity();
        entity.adjustmentId = UUID.randomUUID().toString();
        entity.accountId = command.accountId();
        entity.valueDate = command.valueDate();
        entity.postingDate = postingDate;
        entity.originalAccrual = Precision.trunc5(originalTotal);
        entity.revisedAccrual = Precision.trunc5(revisedTotal);
        entity.deltaAmount = Precision.trunc5(revisedTotal.subtract(originalTotal));
        entity.idempotencyKey = key;
        entity.reasonCode = command.reasonCode();
        AdjustmentEntity saved = adjustments.save(entity);

        refreshProof(command.accountId(), postingDate);
        audit.record(operator, "BACKDATED_ADJUSTMENT", "ADJUSTMENT", saved.adjustmentId,
                "valueDate=" + command.valueDate() + " delta=" + saved.deltaAmount.toPlainString());

        return new Outcome(saved, false, days, "adjustment posted");
    }

    private BigDecimal accrualFor(LocalDate day, BigDecimal balance, String currency,
                                  boolean staff, boolean exempt, String schemeId,
                                  SchemeProvider provider) {
        CalcRequest request = new CalcRequest("replay", currency, day, day.plusDays(1),
                balance, balance, BigDecimal.ZERO, staff, exempt, schemeId, false);
        CalculationResult result = calculator.calculate(request, provider, configuration.fixings());
        return new BigDecimal(result.rawCalculatedAmount());
    }

    private void refreshProof(String accountId, LocalDate businessDate) {
        BigDecimal accrued = accruals.sumAll(accountId);
        BigDecimal adjusted = adjustments.sumAll(accountId);
        BigDecimal capitalized = postings.sumByAccountAndType(accountId, Enums.PostingType.CAPITALIZE.name());
        BigDecimal closing = accrued.add(adjusted).subtract(capitalized);
        ReconciliationService.Proof proof = new ReconciliationService().prove(
                BigDecimal.ZERO, accrued, adjusted, capitalized, closing);
        ledger.persistProof(accountId, businessDate, proof);
    }
}
