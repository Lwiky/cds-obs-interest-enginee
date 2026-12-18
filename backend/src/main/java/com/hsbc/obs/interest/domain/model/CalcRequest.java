package com.hsbc.obs.interest.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * FR-01 inputs. {@code schemeCode} is the simulation-time scheme selection used by the
 * golden presets; when null the runtime resolves the scheme from configuration.
 * {@code schedule} optionally pins a scheme per business date so FR-06 interval splits
 * (for example a weekend rate change) can be replayed through the API.
 */
public record CalcRequest(
        String accountId,
        String currency,
        LocalDate calculationDate,
        LocalDate nextProcessingDate,
        BigDecimal dayEndLedgerBalance,
        BigDecimal totalRelationshipBalance,
        BigDecimal openingAccruedInterest,
        boolean staff,
        boolean nciExemption,
        String schemeCode,
        boolean overdraftEligible,
        Map<LocalDate, String> schedule) {

    public CalcRequest {
        openingAccruedInterest = openingAccruedInterest == null ? BigDecimal.ZERO : openingAccruedInterest;
        totalRelationshipBalance = totalRelationshipBalance == null ? dayEndLedgerBalance : totalRelationshipBalance;
        schedule = schedule == null ? Map.of() : Map.copyOf(schedule);
        if (nextProcessingDate == null || !nextProcessingDate.isAfter(calculationDate)) {
            nextProcessingDate = calculationDate.plusDays(1);
        }
    }

    public CalcRequest(String accountId, String currency, LocalDate calculationDate,
                       LocalDate nextProcessingDate, BigDecimal dayEndLedgerBalance,
                       BigDecimal totalRelationshipBalance, BigDecimal openingAccruedInterest,
                       boolean staff, boolean nciExemption, String schemeCode,
                       boolean overdraftEligible) {
        this(accountId, currency, calculationDate, nextProcessingDate, dayEndLedgerBalance,
                totalRelationshipBalance, openingAccruedInterest, staff, nciExemption,
                schemeCode, overdraftEligible, Map.of());
    }
}
