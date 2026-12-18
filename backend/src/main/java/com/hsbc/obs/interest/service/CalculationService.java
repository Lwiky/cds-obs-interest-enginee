package com.hsbc.obs.interest.service;

import com.hsbc.obs.interest.domain.calc.InterestCalculator;
import com.hsbc.obs.interest.domain.calc.SchemeProvider;
import com.hsbc.obs.interest.domain.model.CalcRequest;
import com.hsbc.obs.interest.domain.model.CalculationResult;
import com.hsbc.obs.interest.persistence.entity.AccrualEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** Orchestrates FR-01…FR-08 calculation and the FR-10 persistence step. */
@Service
@Transactional
public class CalculationService {

    private final InterestCalculator calculator;
    private final ConfigurationService configuration;
    private final LedgerService ledger;
    private final AuditService audit;

    public CalculationService(InterestCalculator calculator, ConfigurationService configuration,
                              LedgerService ledger, AuditService audit) {
        this.calculator = calculator;
        this.configuration = configuration;
        this.ledger = ledger;
        this.audit = audit;
    }

    public record EodOutcome(CalculationResult calculation, String accrualId,
                             BigDecimal persistedStoredAmount, ReconciliationService.Proof proof) {
    }

    @Transactional(readOnly = true)
    public CalculationResult calculate(CalcRequest request) {
        SchemeProvider base = configuration.providerFor(request.accountId(), request.schemeCode());
        SchemeProvider provider = request.schedule().isEmpty()
                ? base
                : (accountId, date) -> {
                    String scheduled = request.schedule().get(date);
                    return scheduled == null
                            ? base.resolve(accountId, date)
                            : configuration.resolve(accountId, date, scheduled);
                };
        return calculator.calculate(request, provider, configuration.fixings());
    }

    public EodOutcome eod(CalcRequest request, String operator) {
        CalculationResult result = calculate(request);
        AccrualEntity accrual = ledger.recordEod(request, result);
        ReconciliationService.Proof proof = ledger.view(request.accountId()).reconciliation();
        audit.record(operator, "EOD_ACCRUAL", "ACCRUAL", accrual.accrualId,
                request.accountId() + " on " + request.calculationDate()
                        + " stored " + result.dailyAccrualStored().toPlainString());
        return new EodOutcome(result, accrual.accrualId, accrual.accruedAmount, proof);
    }
}
