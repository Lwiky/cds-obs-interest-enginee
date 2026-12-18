package com.hsbc.obs.interest.api;

import com.hsbc.obs.interest.persistence.entity.AdjustmentEntity;
import com.hsbc.obs.interest.persistence.entity.PostingEntity;
import com.hsbc.obs.interest.service.AdjustmentService;
import com.hsbc.obs.interest.service.CapitalizationService;
import com.hsbc.obs.interest.service.ReconciliationService;
import org.springframework.web.bind.annotation.GetMapping;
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
@RequestMapping("/api/v1/postings")
public class PostingController {

    private final CapitalizationService capitalization;

    public PostingController(CapitalizationService capitalization) {
        this.capitalization = capitalization;
    }

    public record CapitalizationRequest(String accountId, LocalDate periodStart, LocalDate periodEnd,
                                        LocalDate postingDate) {
    }

    public record CapitalizationResponse(PostingEntity instruction, BigDecimal openingPosition,
                                         BigDecimal accruedInPeriod, BigDecimal adjustmentsInPeriod,
                                         BigDecimal capitalizedAmount, BigDecimal closingPosition,
                                         boolean duplicateSuppressed,
                                         ReconciliationService.Proof reconciliation) {
    }

    @GetMapping
    public List<PostingEntity> postings(@RequestParam(required = false) String accountId) {
        return capitalization.instructions(accountId);
    }

    @PostMapping("/capitalize")
    public CapitalizationResponse capitalize(@RequestBody CapitalizationRequest request,
                                             @RequestHeader(value = "X-Operator", defaultValue = "ops.user")
                                             String operator) {
        if (request.accountId() == null || request.periodStart() == null || request.periodEnd() == null) {
            throw new IllegalArgumentException("accountId, periodStart and periodEnd are required");
        }
        CapitalizationService.Outcome outcome = capitalization.capitalize(request.accountId(),
                request.periodStart(), request.periodEnd(),
                request.postingDate() == null ? request.periodEnd() : request.postingDate(), operator);
        return new CapitalizationResponse(outcome.instruction(), outcome.opening(),
                outcome.accruedInPeriod(), outcome.adjustmentsInPeriod(), outcome.capitalizedAmount(),
                outcome.closingPosition(), outcome.duplicateSuppressed(), outcome.proof());
    }
}
