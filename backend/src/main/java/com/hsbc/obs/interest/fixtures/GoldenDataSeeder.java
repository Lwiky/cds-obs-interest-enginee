package com.hsbc.obs.interest.fixtures;

import com.hsbc.obs.interest.domain.model.SchemeSpec;
import com.hsbc.obs.interest.domain.model.TierCell;
import com.hsbc.obs.interest.persistence.AccountProfileRepository;
import com.hsbc.obs.interest.persistence.AccrualRepository;
import com.hsbc.obs.interest.persistence.AdjustmentRepository;
import com.hsbc.obs.interest.persistence.FixingRepository;
import com.hsbc.obs.interest.persistence.SchemeRepository;
import com.hsbc.obs.interest.persistence.TierCellRepository;
import com.hsbc.obs.interest.persistence.entity.AccountProfileEntity;
import com.hsbc.obs.interest.persistence.entity.AccrualEntity;
import com.hsbc.obs.interest.persistence.entity.AdjustmentEntity;
import com.hsbc.obs.interest.persistence.entity.FixingEntity;
import com.hsbc.obs.interest.persistence.entity.SchemeEntity;
import com.hsbc.obs.interest.persistence.entity.TierCellEntity;
import com.hsbc.obs.interest.service.ConfigurationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Idempotent seeding of the specification's schemes, tier matrices, fixings and
 * account profiles, plus a TC-024 ledger fixture. Safe to run on every start.
 */
@Component
@ConditionalOnProperty(prefix = "obs.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GoldenDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(GoldenDataSeeder.class);

    private final SchemeRepository schemes;
    private final TierCellRepository tiers;
    private final FixingRepository fixings;
    private final AccountProfileRepository profiles;
    private final AccrualRepository accruals;
    private final AdjustmentRepository adjustments;

    public GoldenDataSeeder(SchemeRepository schemes, TierCellRepository tiers, FixingRepository fixings,
                            AccountProfileRepository profiles, AccrualRepository accruals,
                            AdjustmentRepository adjustments) {
        this.schemes = schemes;
        this.tiers = tiers;
        this.fixings = fixings;
        this.profiles = profiles;
        this.accruals = accruals;
        this.adjustments = adjustments;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedSchemes();
        seedFixings();
        seedProfiles();
        seedTc024Ledger();
        log.info("Seeded {} schemes, {} profiles", GoldenFixtures.SCHEMES.size(), profiles.count());
    }

    private void seedSchemes() {
        for (SchemeSpec spec : GoldenFixtures.SCHEMES.values()) {
            SchemeEntity entity = schemes.findById(spec.schemeId()).orElseGet(SchemeEntity::new);
            entity.schemeId = spec.schemeId();
            entity.schemeName = spec.name();
            entity.calcMode = spec.calcMode().name();
            entity.tierMethod = spec.tierMethod().name();
            entity.dayOption = spec.dayOption().name();
            entity.baseRateCode = spec.baseRateCode();
            entity.marginPct = spec.marginPct();
            entity.marginAdditive = spec.marginAdditive();
            entity.minRate = spec.minRate();
            entity.maxRate = spec.maxRate();
            entity.fallbackRateCode = spec.fallbackRateCode();
            schemes.save(entity);

            tiers.deleteBySchemeId(spec.schemeId());
            for (TierCell cell : spec.cells()) {
                TierCellEntity row = new TierCellEntity();
                row.tierId = spec.schemeId() + "-" + cell.index();
                row.schemeId = spec.schemeId();
                row.tierIndex = cell.index();
                row.trbLower = cell.trbLower();
                row.trbUpper = cell.trbUpper();
                row.balLower = cell.balLower();
                row.balUpper = cell.balUpper();
                row.sourceRateCode = cell.sourceRateCode();
                row.baseSpread = cell.baseSpread();
                row.pctVariance = cell.pctVariance();
                row.bonusSpread = cell.bonusSpread();
                row.minRate = cell.minRate();
                row.maxRate = cell.maxRate();
                tiers.save(row);
            }
        }
    }

    private void seedFixings() {
        GoldenFixtures.FIXINGS.entries().forEach((key, rate) -> {
            int split = key.lastIndexOf('|');
            String code = key.substring(0, split);
            String datePart = key.substring(split + 1);
            LocalDate date = "*".equals(datePart)
                    ? ConfigurationService.DEFAULT_FIXING_DATE : LocalDate.parse(datePart);

            FixingEntity entity = fixings.findByRateCodeAndFixingDate(code, date)
                    .orElseGet(FixingEntity::new);
            entity.fixingId = code + "|" + date;
            entity.rateCode = code;
            entity.fixingDate = date;
            entity.tenor = "O/N";
            entity.bidRate = rate;
            entity.offerRate = rate;
            entity.appliedRate = rate;
            entity.status = "ACTIVE";
            fixings.save(entity);
        });
    }

    private void seedProfiles() {
        GoldenFixtures.scenarios().forEach(scenario -> scenario.cases().forEach(scenarioCase -> {
            if (scenarioCase.request() == null) {
                return;
            }
            var request = scenarioCase.request();
            AccountProfileEntity profile = profiles.findById(request.accountId())
                    .orElseGet(() -> AccountProfileEntity.of(request.accountId(),
                            request.currency(), request.schemeCode()));
            profile.currency = request.currency();
            profile.defaultSchemeId = request.schemeCode();
            profile.staffInd = request.staff() ? "Y" : "N";
            profile.nciExemptInd = request.nciExemption() ? "Y" : "N";
            profile.customerGroup = request.staff() ? "GROUP_STAFF" : "GROUP_RETAIL";
            profiles.save(profile);
        }));

        AccountProfileEntity override = profiles.findById("ACC-OVR")
                .orElseGet(() -> AccountProfileEntity.of("ACC-OVR", "HKD", "CIRCCCL00"));
        override.defaultSchemeId = "CIRCCCL00";
        override.schemeOverrideId = "CIRCCCL07";
        override.overrideFromDate = LocalDate.of(2026, 1, 1);
        override.overrideToDate = LocalDate.of(2026, 12, 31);
        profiles.save(override);

        for (String account : new String[]{"ACC-022", "ACC-023"}) {
            AccountProfileEntity profile = profiles.findById(account)
                    .orElseGet(() -> AccountProfileEntity.of(account, "HKD", "SCH-HKD-C-05"));
            profile.defaultSchemeId = "SCH-HKD-C-05";
            profiles.save(profile);
        }
    }

    private void seedTc024Ledger() {
        if (!accruals.findByAccountIdOrderByAccrualDateAsc("ACC-TC024").isEmpty()) {
            return;
        }
        AccountProfileEntity profile = profiles.findById("ACC-TC024")
                .orElseGet(() -> AccountProfileEntity.of("ACC-TC024", "HKD", "SCH-HKD-C-05"));
        profiles.save(profile);

        accruals.save(accrual("ACC-TC024", LocalDate.of(2026, 1, 31), new BigDecimal("1000.00000")));
        accruals.save(accrual("ACC-TC024", LocalDate.of(2026, 2, 15), new BigDecimal("100.00000")));

        AdjustmentEntity adjustment = new AdjustmentEntity();
        adjustment.adjustmentId = UUID.randomUUID().toString();
        adjustment.accountId = "ACC-TC024";
        adjustment.valueDate = LocalDate.of(2026, 2, 13);
        adjustment.postingDate = LocalDate.of(2026, 2, 16);
        adjustment.originalAccrual = new BigDecimal("0.00000");
        adjustment.revisedAccrual = new BigDecimal("20.00000");
        adjustment.deltaAmount = new BigDecimal("20.00000");
        adjustment.idempotencyKey = "SEED-TC024-ADJUSTMENT";
        adjustment.reasonCode = "OPENING_FIXTURE";
        adjustments.save(adjustment);
    }

    private AccrualEntity accrual(String accountId, LocalDate date, BigDecimal amount) {
        AccrualEntity entity = new AccrualEntity();
        entity.accrualId = UUID.randomUUID().toString();
        entity.accountId = accountId;
        entity.currency = "HKD";
        entity.schemeId = "SCH-HKD-C-05";
        entity.accrualDate = date;
        entity.dayEndBalance = new BigDecimal("100000.00");
        entity.appliedRate = new BigDecimal("0.05");
        entity.dailyFactor = new BigDecimal("0.00013698630136");
        entity.accruedAmount = amount;
        entity.interestType = "CREDIT";
        entity.status = "POSTED";
        return entity;
    }
}
