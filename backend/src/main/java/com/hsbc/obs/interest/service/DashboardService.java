package com.hsbc.obs.interest.service;

import com.hsbc.obs.interest.domain.model.Enums;
import com.hsbc.obs.interest.domain.precision.Precision;
import com.hsbc.obs.interest.persistence.AccrualRepository;
import com.hsbc.obs.interest.persistence.AuditRepository;
import com.hsbc.obs.interest.persistence.PostingRepository;
import com.hsbc.obs.interest.persistence.ReconciliationRepository;
import com.hsbc.obs.interest.persistence.entity.AccrualEntity;
import com.hsbc.obs.interest.persistence.entity.AuditEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Portfolio KPIs for the console dashboard. */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private final AccrualRepository accruals;
    private final PostingRepository postings;
    private final ReconciliationRepository reconciliations;
    private final AuditRepository audits;

    public DashboardService(AccrualRepository accruals, PostingRepository postings,
                            ReconciliationRepository reconciliations, AuditRepository audits) {
        this.accruals = accruals;
        this.postings = postings;
        this.reconciliations = reconciliations;
        this.audits = audits;
    }

    public record TrendPoint(LocalDate date, BigDecimal credit, BigDecimal nci) {
    }

    public record Dashboard(long accountsProcessed, BigDecimal totalCreditAccrued,
                            BigDecimal totalNciCharged, long postingsIssued,
                            long reconciliationAlarms, List<TrendPoint> trend,
                            List<AuditEntity> recentActivity) {
    }

    public Dashboard summary() {
        List<AccrualEntity> rows = accruals.findAll();

        BigDecimal credit = rows.stream()
                .filter(row -> Enums.InterestType.CREDIT.name().equals(row.interestType))
                .map(row -> row.accruedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal nci = rows.stream()
                .filter(row -> Enums.InterestType.NCI.name().equals(row.interestType))
                .map(row -> row.accruedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<LocalDate, BigDecimal> creditByDate = new TreeMap<>();
        Map<LocalDate, BigDecimal> nciByDate = new TreeMap<>();
        for (AccrualEntity row : rows) {
            Map<LocalDate, BigDecimal> target = Enums.InterestType.NCI.name().equals(row.interestType)
                    ? nciByDate : creditByDate;
            target.merge(row.accrualDate, row.accruedAmount, BigDecimal::add);
        }
        List<TrendPoint> trend = creditByDate.entrySet().stream()
                .map(entry -> new TrendPoint(entry.getKey(), Precision.trunc5(entry.getValue()),
                        Precision.trunc5(nciByDate.getOrDefault(entry.getKey(), BigDecimal.ZERO))))
                .collect(Collectors.toList());

        return new Dashboard(
                accruals.countDistinctAccounts(),
                Precision.trunc5(credit),
                Precision.trunc5(nci.abs()),
                postings.count(),
                reconciliations.countByStatus(Enums.ReconStatus.ALARM.name()),
                trend,
                audits.findTop100ByOrderByOccurredAtDesc().stream().limit(10).toList());
    }
}
