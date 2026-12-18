package com.hsbc.obs.interest.api;

import com.hsbc.obs.interest.domain.model.CalcRequest;
import com.hsbc.obs.interest.domain.model.CalculationResult;
import com.hsbc.obs.interest.service.CalculationService;
import com.hsbc.obs.interest.service.ReconciliationService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/interest")
public class CalculationController {

    private final CalculationService calculations;

    public CalculationController(CalculationService calculations) {
        this.calculations = calculations;
    }

    public record EodResponse(CalculationResult calculation, String accrualId,
                              java.math.BigDecimal persistedStoredAmount,
                              ReconciliationService.Proof reconciliation) {
    }

    @PostMapping("/calculate")
    public CalculationResult calculate(@RequestBody CalcRequest request) {
        validate(request);
        return calculations.calculate(request);
    }

    @PostMapping("/eod")
    public EodResponse eod(@RequestBody CalcRequest request,
                           @RequestHeader(value = "X-Operator", defaultValue = "ops.user") String operator) {
        validate(request);
        CalculationService.EodOutcome outcome = calculations.eod(request, operator);
        return new EodResponse(outcome.calculation(), outcome.accrualId(),
                outcome.persistedStoredAmount(), outcome.proof());
    }

    private static void validate(CalcRequest request) {
        if (request == null
                || request.accountId() == null || request.accountId().isBlank()
                || request.currency() == null || request.currency().isBlank()
                || request.calculationDate() == null
                || request.dayEndLedgerBalance() == null) {
            throw new IllegalArgumentException(
                    "accountId, currency, calculationDate and dayEndLedgerBalance are required");
        }
        if (request.currency().length() != 3) {
            throw new IllegalArgumentException("currency must be a three-letter ISO code");
        }
    }
}
