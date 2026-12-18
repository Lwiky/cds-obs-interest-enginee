package com.hsbc.obs.interest.api;

import com.hsbc.obs.interest.persistence.entity.AdjustmentEntity;
import com.hsbc.obs.interest.service.AdjustmentService;
import com.hsbc.obs.interest.service.LedgerService;
import com.hsbc.obs.interest.service.ReconciliationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class LedgerController {

    private final LedgerService ledger;
    private final AdjustmentService adjustments;

    public LedgerController(LedgerService ledger, AdjustmentService adjustments) {
        this.ledger = ledger;
        this.adjustments = adjustments;
    }

    public record AdjustmentRequest(String accountId, LocalDate valueDate, LocalDate postingDate,
                                    BigDecimal deltaBalance, String reasonCode,
                                    String idempotencyKey, String schemeCode) {
    }

    public record AdjustmentResponse(AdjustmentEntity adjustment, boolean duplicateSuppressed,
                                     int replayedDays, String message) {
    }

    @GetMapping("/ledger/{accountId}")
    public LedgerService.LedgerView ledgerView(@PathVariable String accountId) {
        return ledger.view(accountId);
    }

    @GetMapping("/adjustments")
    public List<AdjustmentEntity> adjustments(@RequestParam(required = false) String accountId) {
        return accountId == null || accountId.isBlank()
                ? adjustments.findAll()
                : adjustments.findByAccount(accountId);
    }

    @PostMapping("/adjustments")
    public AdjustmentResponse postAdjustment(@RequestBody AdjustmentRequest request,
                                            @RequestHeader(value = "X-Operator", defaultValue = "ops.user")
                                            String operator) {
        if (request.accountId() == null || request.valueDate() == null || request.deltaBalance() == null) {
            throw new IllegalArgumentException("accountId, valueDate and deltaBalance are required");
        }
        AdjustmentService.Outcome outcome = adjustments.post(new AdjustmentService.Command(
                request.accountId(), request.valueDate(), request.postingDate(), request.deltaBalance(),
                request.reasonCode() == null ? "BACKDATED_DEPOSIT" : request.reasonCode(),
                request.idempotencyKey(), request.schemeCode()), operator);
        return new AdjustmentResponse(outcome.adjustment(), outcome.duplicateSuppressed(),
                outcome.replayedDays(), outcome.message());
    }

    @GetMapping("/reconciliation/{accountId}")
    public ReconciliationService.Proof reconciliation(@PathVariable String accountId) {
        return ledger.view(accountId).reconciliation();
    }
}
