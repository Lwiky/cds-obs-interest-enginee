package com.hsbc.obs.interest.service;

import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.precision.Precision;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/** FR-10 roll-forward proof: opening + accruals + adjustments - capitalized = closing. */
@Service
public class ReconciliationService {

    public static final BigDecimal TOLERANCE = new BigDecimal("0.00001");

    public record Proof(BigDecimal opening, BigDecimal accruals, BigDecimal adjustments,
                        BigDecimal capitalized, BigDecimal closing, BigDecimal residual,
                        Enums.ReconStatus status, BigDecimal tolerance) {
    }

    public Proof prove(BigDecimal opening, BigDecimal accruals, BigDecimal adjustments,
                       BigDecimal capitalized, BigDecimal observedClosing) {
        BigDecimal computedClosing = opening.add(accruals).add(adjustments).subtract(capitalized);
        BigDecimal residual = computedClosing.subtract(observedClosing);
        Enums.ReconStatus status = residual.abs().compareTo(TOLERANCE) <= 0
                ? Enums.ReconStatus.BALANCED : Enums.ReconStatus.ALARM;

        return new Proof(Precision.trunc5(opening), Precision.trunc5(accruals),
                Precision.trunc5(adjustments), Precision.trunc5(capitalized),
                Precision.trunc5(observedClosing), Precision.trunc5(residual), status, TOLERANCE);
    }
}
